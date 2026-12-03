package com.kingbrezz.herobrine.haunt;

import com.kingbrezz.herobrine.HerobrineConfig;
import com.kingbrezz.herobrine.ModSounds;
import com.kingbrezz.herobrine.entity.HerobrineEntity;
import com.kingbrezz.herobrine.entity.ModEntities;
import com.kingbrezz.herobrine.network.JumpscarePayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The "director": decides when and how Herobrine bothers each player.
 * Escalates with play time: quiet at first (a figure far away, steps behind you, a missing torch),
 * then time shifts, stalking, ambushes, and finally rushes.
 */
public final class HauntDirector {
    private static final Map<UUID, State> STATES = new HashMap<>();

    private HauntDirector() {
    }

    private static final class Task {
        int delay;
        final Runnable run;

        Task(int delay, Runnable run) {
            this.delay = delay;
            this.run = run;
        }
    }

    private static final class State {
        int age;                 // ticks since the player joined
        int cooldown;            // ticks until the next event
        final List<BlockPos> breaks = new ArrayList<>();   // recent blocks broken (straight-tunnel detection)
        int mineCooldown = 20 * 60 * 6;                    // ticks until a mining ambush may happen by itself
        int mineTry;                                       // throttle between detection attempts
        boolean mineArmed;                                 // /herobrine mine_ambush: the next straight tunnel gets one
        int ambience = 20 * 40;  // ticks until the next ambience sound
        final List<Task> tasks = new ArrayList<>();

        State(RandomSource r) {
            this.cooldown = 20 * (150 + r.nextInt(150)); // first event 2.5 - 5 min after joining
        }
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(HauntDirector::tick);
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, blockState, blockEntity) -> {
            if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
                onBlockBroken(serverLevel, serverPlayer, pos);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> STATES.remove(handler.getPlayer().getUUID()));
    }

    // ───────────────────────────── scheduling ─────────────────────────────

    private static void tick(MinecraftServer server) {
        HerobrineConfig config = HerobrineConfig.get();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerLevel level = (ServerLevel) player.level();
            State state = STATES.computeIfAbsent(player.getUUID(), id -> new State(level.getRandom()));
            state.age++;
            if (state.mineCooldown > 0) {
                state.mineCooldown--;
            }
            if (state.mineTry > 0) {
                state.mineTry--;
            }
            runTasks(state);

            if (!config.enabled || level.dimension() != Level.OVERWORLD
                    || player.isSpectator() || player.isSleeping() || !player.isAlive()) {
                continue;
            }
            if (config.ambience && --state.ambience <= 0) {
                state.ambience = 20 * (60 + level.getRandom().nextInt(90));   // every 1 - 2.5 min
                playAmbience(level, player);
            }
            if (--state.cooldown > 0) {
                continue;
            }
            if (hasActive(level, player)) {
                state.cooldown = 100;
                continue;
            }
            HauntEvent event = pick(level, player, state);
            boolean fired = trigger(player, event);
            state.cooldown = fired ? nextCooldown(level, state) : 20 * 20; // couldn't fire -> retry in 20 s
        }
    }

    private static void runTasks(State state) {
        if (state.tasks.isEmpty()) {
            return;
        }
        List<Runnable> due = new ArrayList<>();
        Iterator<Task> it = state.tasks.iterator();
        while (it.hasNext()) {
            Task t = it.next();
            if (--t.delay <= 0) {
                due.add(t.run);
                it.remove();
            }
        }
        for (Runnable r : due) { // run after the loop: a task may queue new tasks
            r.run();
        }
    }

    private static void later(ServerPlayer player, int ticks, Runnable run) {
        State state = STATES.get(player.getUUID());
        if (state != null) {
            state.tasks.add(new Task(ticks, run));
        }
    }

    private static HauntEvent pick(ServerLevel level, ServerPlayer player, State state) {
        int minutes = state.age / 1200;
        boolean cave = isCave(level, player);
        boolean house = isHouse(level, player);
        int total = 0;
        for (HauntEvent e : HauntEvent.values()) {
            if (available(e, minutes, cave, house)) {
                total += weight(e, house);
            }
        }
        int roll = level.getRandom().nextInt(total);
        for (HauntEvent e : HauntEvent.values()) {
            if (!available(e, minutes, cave, house)) {
                continue;
            }
            roll -= weight(e, house);
            if (roll < 0) {
                return e;
            }
        }
        return HauntEvent.AMBIENT;
    }

    private static boolean available(HauntEvent e, int minutes, boolean cave, boolean house) {
        if (minutes < e.unlockMinutes) {
            return false;
        }
        if (e == HauntEvent.CAVE_SFX) {
            return cave;
        }
        if (e == HauntEvent.HOUSE_DOORS || e == HauntEvent.HOUSE_GLASS) {
            return house;
        }
        return true;
    }

    private static int weight(HauntEvent e, boolean house) {
        return e == HauntEvent.TIME && house ? e.weight * 3 : e.weight;
    }

    private static int nextCooldown(ServerLevel level, State state) {
        double ramp = Math.min(1.0, state.age / (20.0 * 60 * 60));       // 0..1 over the first hour
        double baseSeconds = 240 - 150 * ramp;                            // 4 min -> 1.5 min
        int intensity = Math.max(10, HerobrineConfig.get().intensity);
        double seconds = (baseSeconds + level.getRandom().nextInt(60)) * 100.0 / intensity;
        return (int) (Math.max(15.0, seconds) * 20);
    }

    private static boolean hasActive(ServerLevel level, ServerPlayer player) {
        UUID id = player.getUUID();
        return !level.getEntities(ModEntities.HEROBRINE, h -> id.equals(h.getTargetId())).isEmpty();
    }

    // ───────────────────────────── events ─────────────────────────────

    /** Fires one event. Returns false when it could not happen (no spot found, nothing to touch, ...). */
    public static boolean trigger(ServerPlayer player, HauntEvent event) {
        ServerLevel level = (ServerLevel) player.level();
        return switch (event) {
            case WATCH -> spawnHerobrine(level, player, HerobrineEntity.Mode.WATCH);
            case BEHIND -> spawnHerobrine(level, player, HerobrineEntity.Mode.AMBUSH);
            case RUSH -> spawnHerobrine(level, player, HerobrineEntity.Mode.RUSH);
            case STALK -> spawnHerobrine(level, player, HerobrineEntity.Mode.STALK);
            case TORCHES -> snuffTorches(level, player);
            case DOORS -> toggleDoors(level, player);
            case HOUSE_DOORS -> houseDoors(level, player);
            case HOUSE_GLASS -> houseGlass(level, player);
            case MINE_AMBUSH -> armMine(player);
            case TIME -> shiftTime(level, player);
            case THUNDER -> thunder(level, player);
            case AMBIENT -> ambient(level, player);
            case CAVE_SFX -> caveSfx(level, player);
            case FOOTSTEPS -> footsteps(level, player);
            case KNOCK -> knock(level, player);
            case BREATH -> breath(level, player);
            case FAKE_MOB -> fakeMob(level, player);
            case DARKNESS -> darkness(level, player);
            case CHAT -> chat(player);
            case FAKE_JOIN -> fakeJoin(player);
            case FAKE_ERROR -> {
                send(player, JumpscarePayload.ERROR);
                yield true;
            }
            case JUMPSCARE -> {
                jumpscare(player);
                yield true;
            }
        };
    }

    /**
     * Punishment for meeting his eyes: Darkness + Nausea for 3 s and Wither for 4 s.
     * Uses the vanilla /effect command so the effect ids stay stable across versions.
     * Wither is skipped when the player has 2 hearts or less, so it can never be what kills them.
     */
    public static void curse(ServerPlayer player) {
        MinecraftServer server = ((ServerLevel) player.level()).getServer();
        var source = server.createCommandSourceStack().withSuppressedOutput();
        String who = player.getUUID().toString();
        server.getCommands().performPrefixedCommand(source, "effect give " + who + " minecraft:darkness 3 0 true");
        server.getCommands().performPrefixedCommand(source, "effect give " + who + " minecraft:nausea 3 0 true");
        if (player.getHealth() > 4.0F) {
            server.getCommands().performPrefixedCommand(source, "effect give " + who + " minecraft:wither 4 0 true");
        }
    }

    private static void send(ServerPlayer player, int kind) {
        ServerPlayNetworking.send(player, new JumpscarePayload(kind));
    }

    /** Full-screen face + scream on the player's client. */
    public static void jumpscare(ServerPlayer player) {
        send(player, JumpscarePayload.FULL);
    }

    public static int clear(ServerLevel level) {
        List<? extends HerobrineEntity> all = level.getEntities(ModEntities.HEROBRINE, e -> true);
        int n = all.size();
        for (HerobrineEntity e : all) {
            e.discard();
        }
        return n;
    }

    private static void sound(ServerLevel level, double x, double y, double z, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, x, y, z, sound, SoundSource.AMBIENT, volume, pitch);
    }

    /** Horizontal unit vector pointing away from where the player looks. */
    private static Vec3 behind(ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(-look.x, 0, -look.z);
        return flat.lengthSqr() < 1.0E-4 ? Vec3.ZERO : flat.normalize();
    }

    // --- Herobrine himself ---

    private static Optional<Vec3> chooseSpot(ServerLevel level, ServerPlayer player, HerobrineEntity.Mode mode) {
        boolean openSky = level.canSeeSky(player.blockPosition());
        return switch (mode) {
            case WATCH -> openSky ? findSpot(level, player, 30, 52, 60, 125) : findSpot(level, player, 12, 26, 60, 125);
            case AMBUSH -> findSpot(level, player, 4, 6, 140, 180);
            case RUSH -> openSky ? findSpot(level, player, 22, 30, 80, 150) : findSpot(level, player, 12, 20, 80, 150);
            case STALK -> openSky ? findSpot(level, player, 26, 38, 90, 170) : findSpot(level, player, 14, 24, 90, 170);
            case MINE -> Optional.empty();   // MINE is created by the mining detection, never by a random spot
        };
    }

    /**
     * Starts an appearance: first the omen (a sound that warns the player something is about to happen),
     * then he materialises a few seconds later at a freshly chosen spot.
     */
    private static boolean spawnHerobrine(ServerLevel level, ServerPlayer player, HerobrineEntity.Mode mode) {
        if (hasActive(level, player) || chooseSpot(level, player, mode).isEmpty()) {
            return false;
        }
        boolean danger = mode == HerobrineEntity.Mode.AMBUSH || mode == HerobrineEntity.Mode.RUSH;
        RandomSource r = level.getRandom();
        sound(level, player.getX(), player.getY(), player.getZ(),
                danger ? ModSounds.OMEN_DANGER : ModSounds.OMEN_CALM, 1.0F, 1.0F);
        int delay = danger ? 50 + r.nextInt(40) : 80 + r.nextInt(60);       // 2.5-4.5 s / 4-7 s after the omen
        later(player, delay, () -> materialize(level, player, mode, danger));
        return true;
    }

    private static void materialize(ServerLevel level, ServerPlayer player, HerobrineEntity.Mode mode, boolean danger) {
        if (!player.isAlive() || player.level() != level || hasActive(level, player)) {
            return;
        }
        Optional<Vec3> spot = chooseSpot(level, player, mode);
        if (spot.isEmpty()) {
            return;
        }
        Vec3 at = spot.get();
        HerobrineEntity herobrine = new HerobrineEntity(ModEntities.HEROBRINE, level);
        herobrine.setPos(at.x, at.y, at.z);
        herobrine.begin(player, mode);
        level.addFreshEntity(herobrine);
        sound(level, at.x, at.y, at.z, ModSounds.APPEAR, 1.0F, 1.0F);
        if (danger) {   // a heartbeat so the player has a reason to turn around
            sound(level, player.getX(), player.getY(), player.getZ(), ModSounds.HEARTBEAT, 0.7F, 1.0F);
        }
    }

    /**
     * Finds a place to stand: random direction at an angle of [minOff, maxOff] degrees away from where the
     * player looks (so he never pops into view), clear line of sight, solid floor and 2 free blocks of air.
     */
    private static Optional<Vec3> findSpot(ServerLevel level, ServerPlayer player,
                                           double minDist, double maxDist, double minOff, double maxOff) {
        RandomSource r = level.getRandom();
        Vec3 eye = player.getEyePosition();
        int baseY = player.getBlockY();
        for (int attempt = 0; attempt < 48; attempt++) {
            double off = minOff + r.nextDouble() * (maxOff - minOff);
            if (r.nextBoolean()) {
                off = -off;
            }
            double angle = Math.toRadians(player.getYRot() + off);
            double dist = minDist + r.nextDouble() * (maxDist - minDist);
            int bx = Mth.floor(player.getX() - Math.sin(angle) * dist);
            int bz = Mth.floor(player.getZ() + Math.cos(angle) * dist);
            if (!level.hasChunkAt(new BlockPos(bx, baseY, bz))) {
                continue;
            }
            for (int y = baseY + 6; y >= baseY - 8; y--) {
                BlockPos feet = new BlockPos(bx, y, bz);
                if (!canStand(level, feet)) {
                    continue;
                }
                Vec3 head = new Vec3(bx + 0.5, y + 1.62, bz + 0.5);
                HitResult hit = level.clip(new ClipContext(eye, head,
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                if (hit.getType() == HitResult.Type.MISS) {
                    return Optional.of(new Vec3(bx + 0.5, y, bz + 0.5));
                }
                break; // highest standable spot of this column has no line of sight -> try another column
            }
        }
        return Optional.empty();
    }

    /** Solid floor below, two blocks of free air, no fluid. */
    public static boolean canStand(ServerLevel level, BlockPos feet) {
        BlockPos below = feet.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
                && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
                && level.getFluidState(feet).isEmpty()
                && !level.getBlockState(below).is(Blocks.MAGMA_BLOCK);
    }

    // --- blocks ---

    private static boolean isLightSource(BlockState s) {
        return s.is(Blocks.TORCH) || s.is(Blocks.WALL_TORCH)
                || s.is(Blocks.SOUL_TORCH) || s.is(Blocks.SOUL_WALL_TORCH)
                || s.is(Blocks.LANTERN) || s.is(Blocks.SOUL_LANTERN)
                || ((s.is(Blocks.CAMPFIRE) || s.is(Blocks.SOUL_CAMPFIRE)) && s.getValue(BlockStateProperties.LIT));
    }

    /** Silently removes 1-3 light sources close by that the player is NOT looking at. */
    private static boolean snuffTorches(ServerLevel level, ServerPlayer player) {
        if (!HerobrineConfig.get().blockBreaking) {
            return false;
        }
        BlockPos c = player.blockPosition();
        Vec3 look = player.getLookAngle();
        Vec3 eye = player.getEyePosition();
        int r = 22;
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-r, -8, -r), c.offset(r, 8, r))) {
            if (!level.hasChunkAt(pos)) {
                continue;
            }
            if (!isLightSource(level.getBlockState(pos))) {
                continue;
            }
            Vec3 to = Vec3.atCenterOf(pos).subtract(eye).normalize();
            if (look.dot(to) > 0.45) {
                continue; // inside the player's field of view
            }
            found.add(pos.immutable());
        }
        if (found.isEmpty()) {
            return false;
        }
        Collections.shuffle(found, new java.util.Random(level.getRandom().nextLong()));
        int count = Math.min(found.size(), 1 + level.getRandom().nextInt(3));
        for (int i = 0; i < count; i++) {
            BlockPos pos = found.get(i);
            BlockState s = level.getBlockState(pos);
            if (s.is(Blocks.CAMPFIRE) || s.is(Blocks.SOUL_CAMPFIRE)) {
                level.setBlock(pos, s.setValue(BlockStateProperties.LIT, false), 3);
            } else {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        return true;
    }

    private static boolean isLowerWoodDoor(BlockState s) {
        return s.is(BlockTags.WOODEN_DOORS) && s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER;
    }

    private static boolean isGlass(BlockState s) {
        String path = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return path.equals("glass") || path.endsWith("_glass") || path.equals("glass_pane") || path.endsWith("_glass_pane");
    }

    /** Shuffled positions around the player whose block matches; optionally only those outside the field of view. */
    private static List<BlockPos> findBlocks(ServerLevel level, ServerPlayer player, int rx, int ry,
                                             Predicate<BlockState> test, boolean outOfView) {
        BlockPos c = player.blockPosition();
        Vec3 look = player.getLookAngle();
        Vec3 eye = player.getEyePosition();
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-rx, -ry, -rx), c.offset(rx, ry, rx))) {
            if (!level.hasChunkAt(pos) || !test.test(level.getBlockState(pos))) {
                continue;
            }
            if (outOfView && look.dot(Vec3.atCenterOf(pos).subtract(eye).normalize()) > 0.45) {
                continue;
            }
            found.add(pos.immutable());
        }
        Collections.shuffle(found, new java.util.Random(level.getRandom().nextLong()));
        return found;
    }

    private static void toggleDoor(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (!isLowerWoodDoor(s)) {
            return;
        }
        boolean open = s.getValue(BlockStateProperties.OPEN);
        level.setBlock(pos, s.setValue(BlockStateProperties.OPEN, !open), 10);
        level.playSound(null, pos, open ? SoundEvents.WOODEN_DOOR_CLOSE : SoundEvents.WOODEN_DOOR_OPEN,
                SoundSource.BLOCKS, 1.0F, 0.8F + level.getRandom().nextFloat() * 0.2F);
    }

    /** A wooden door nearby (out of sight) swings open or shut by itself, with the usual creak. */
    private static boolean toggleDoors(ServerLevel level, ServerPlayer player) {
        if (!HerobrineConfig.get().blockBreaking) {
            return false;
        }
        List<BlockPos> doors = findBlocks(level, player, 18, 6, HauntDirector::isLowerWoodDoor, true);
        if (doors.isEmpty()) {
            return false;
        }
        int count = Math.min(doors.size(), 1 + level.getRandom().nextInt(2));
        for (int i = 0; i < count; i++) {
            toggleDoor(level, doors.get(i));
        }
        return true;
    }

    /** HOUSE ONLY: 2-3 random doors open or slam shut one after another, a second or so apart. */
    private static boolean houseDoors(ServerLevel level, ServerPlayer player) {
        if (!HerobrineConfig.get().blockBreaking || !isHouse(level, player)) {
            return false;
        }
        List<BlockPos> doors = findBlocks(level, player, 14, 5, HauntDirector::isLowerWoodDoor, false);
        if (doors.isEmpty()) {
            return false;
        }
        int count = Math.min(doors.size(), 2 + level.getRandom().nextInt(2));
        for (int i = 0; i < count; i++) {
            BlockPos pos = doors.get(i);
            later(player, i == 0 ? 1 : 15 + i * 25 + level.getRandom().nextInt(15), () -> toggleDoor(level, pos));
        }
        return true;
    }

    /** HOUSE ONLY: a window (glass block or pane) out of sight shatters by itself, sometimes a second one right after. */
    private static boolean houseGlass(ServerLevel level, ServerPlayer player) {
        if (!HerobrineConfig.get().blockBreaking || !isHouse(level, player)) {
            return false;
        }
        List<BlockPos> glass = findBlocks(level, player, 10, 4, HauntDirector::isGlass, true);
        if (glass.isEmpty()) {
            return false;
        }
        level.destroyBlock(glass.get(0), false, null);
        if (glass.size() > 1 && level.getRandom().nextBoolean()) {
            BlockPos second = glass.get(1);
            later(player, 30 + level.getRandom().nextInt(40), () -> {
                if (isGlass(level.getBlockState(second))) {
                    level.destroyBlock(second, false, null);
                }
            });
        }
        return true;
    }

    // --- mining ambush: Herobrine behind the wall ---

    /** Direction a straight 1x2 tunnel runs in, and its farthest column at floor level. */
    private record Line(Direction dir, BlockPos lastFloor) {
    }

    private static boolean isUnderground(ServerLevel level, ServerPlayer player) {
        return !level.canSeeSky(player.blockPosition()) && player.getBlockY() < 62;
    }

    /** /herobrine mine_ambush: the next straight tunnel you dig gets him behind the wall. */
    private static boolean armMine(ServerPlayer player) {
        State state = STATES.get(player.getUUID());
        if (state == null) {
            return false;
        }
        state.mineArmed = true;
        player.sendSystemMessage(Component.literal("Armed: dig a straight 1x2 tunnel (6+ blocks) underground."));
        return true;
    }

    private static void onBlockBroken(ServerLevel level, ServerPlayer player, BlockPos pos) {
        HerobrineConfig config = HerobrineConfig.get();
        State state = STATES.get(player.getUUID());
        if (state == null || !config.enabled || !config.blockBreaking || level.dimension() != Level.OVERWORLD) {
            return;
        }
        List<BlockPos> breaks = state.breaks;
        if (!breaks.isEmpty() && breaks.get(breaks.size() - 1).distSqr(pos) > 9.0) {
            breaks.clear();                                 // not the same tunnel any more
        }
        breaks.add(pos.immutable());
        if (breaks.size() > 10) {
            breaks.remove(0);
        }
        if (state.mineTry > 0 || breaks.size() < 6 || !isUnderground(level, player)) {
            return;
        }
        Optional<Line> line = straightLine(breaks);
        if (line.isEmpty()) {
            return;
        }
        boolean allowed = state.mineArmed || (state.mineCooldown <= 0 && state.age >= 20 * 60 * 8);
        if (!allowed) {
            return;
        }
        state.mineTry = 20 * 10;                            // at most one attempt every 10 s
        if (!state.mineArmed && level.getRandom().nextInt(100) >= 40) {
            return;                                         // by itself: 40 % chance per attempt
        }
        if (hasActive(level, player) || !buildMineAmbush(level, player, line.get())) {
            return;
        }
        state.mineArmed = false;
        int intensity = Math.max(10, config.intensity);
        state.mineCooldown = (int) (20.0 * 60 * (5 + level.getRandom().nextInt(4)) * 100.0 / intensity);   // next one in 5-8 min
        breaks.clear();
    }

    /** True tunnel: the last 6-10 breaks form an unbroken run of columns, 2 blocks high, along one axis. */
    private static Optional<Line> straightLine(List<BlockPos> b) {
        BlockPos first = b.get(0);
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        boolean sameX = true;
        boolean sameZ = true;
        for (BlockPos p : b) {
            minY = Math.min(minY, p.getY());
            maxY = Math.max(maxY, p.getY());
            sameX &= p.getX() == first.getX();
            sameZ &= p.getZ() == first.getZ();
        }
        if (maxY - minY != 1 || sameX == sameZ) {
            return Optional.empty();
        }
        boolean alongX = sameZ;                             // all z equal -> the tunnel runs along x
        java.util.Set<Integer> columns = new java.util.HashSet<>();
        int lo = Integer.MAX_VALUE;
        int hi = Integer.MIN_VALUE;
        for (BlockPos p : b) {
            int c = alongX ? p.getX() : p.getZ();
            columns.add(c);
            lo = Math.min(lo, c);
            hi = Math.max(hi, c);
        }
        if (columns.size() < 3 || hi - lo + 1 != columns.size()) {
            return Optional.empty();
        }
        BlockPos end = b.get(b.size() - 1);
        int delta = alongX ? end.getX() - first.getX() : end.getZ() - first.getZ();
        if (delta == 0) {
            return Optional.empty();
        }
        Direction dir = alongX ? (delta > 0 ? Direction.EAST : Direction.WEST) : (delta > 0 ? Direction.SOUTH : Direction.NORTH);
        int farColumn = delta > 0 ? hi : lo;
        BlockPos last = alongX ? new BlockPos(farColumn, minY, first.getZ()) : new BlockPos(first.getX(), minY, farColumn);
        return Optional.of(new Line(dir, last));
    }

    /**
     * Ahead of the tunnel: one layer of wall stays, and right behind it two blocks are carved out for him.
     * Only done when the chamber would stay completely sealed (no air, fluid or falling blocks around it).
     */
    private static boolean buildMineAmbush(ServerLevel level, ServerPlayer player, Line line) {
        BlockPos w0 = line.lastFloor().relative(line.dir());     // the 1-block wall that stays
        BlockPos w1 = w0.above();
        BlockPos c0 = w0.relative(line.dir());                   // his 2-block chamber
        BlockPos c1 = c0.above();
        if (!level.hasChunkAt(c0)) {
            return false;
        }
        for (BlockPos wall : new BlockPos[]{w0, w1}) {
            BlockState ws = level.getBlockState(wall);
            if (ws.isAir() || !ws.getFluidState().isEmpty()) {
                return false;
            }
        }
        if (!HerobrineEntity.isBreakable(level, c0) || !HerobrineEntity.isBreakable(level, c1)) {
            return false;
        }
        BlockPos floor = c0.below();
        if (!level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)) {
            return false;
        }
        for (BlockPos c : new BlockPos[]{c0, c1}) {
            for (Direction d : Direction.values()) {
                BlockPos n = c.relative(d);
                if (n.equals(c0) || n.equals(c1) || n.equals(w0) || n.equals(w1)) {
                    continue;
                }
                BlockState ns = level.getBlockState(n);
                if (ns.isAir() || !ns.getFluidState().isEmpty() || ns.getBlock() instanceof FallingBlock) {
                    return false;
                }
            }
        }
        level.setBlock(c0, Blocks.AIR.defaultBlockState(), 3);   // silent, so the player hears nothing
        level.setBlock(c1, Blocks.AIR.defaultBlockState(), 3);
        HerobrineEntity herobrine = new HerobrineEntity(ModEntities.HEROBRINE, level);
        herobrine.setPos(c0.getX() + 0.5, c0.getY(), c0.getZ() + 0.5);
        herobrine.begin(player, HerobrineEntity.Mode.MINE);
        level.addFreshEntity(herobrine);
        return true;
    }

    /** Darkness for a few seconds (vanilla /effect, so the effect id stays stable). */
    public static void darknessEffect(ServerPlayer player, int seconds) {
        MinecraftServer server = ((ServerLevel) player.level()).getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                "effect give " + player.getUUID() + " minecraft:darkness " + seconds + " 0 true");
    }

    /** Spawn egg: a Herobrine that stares at the user, standing where the egg was used. */
    public static boolean spawnFromEgg(ServerLevel level, ServerPlayer player, BlockPos pos) {
        if (hasActive(level, player)) {
            player.sendSystemMessage(Component.literal("Herobrine is already with you."));
            return false;
        }
        HerobrineEntity herobrine = new HerobrineEntity(ModEntities.HEROBRINE, level);
        herobrine.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        herobrine.begin(player, HerobrineEntity.Mode.WATCH);
        herobrine.disableApproachVanish();
        level.addFreshEntity(herobrine);
        return true;
    }

    // --- time, weather, light ---

    /** Daylight turns into night in a heartbeat; he shows up a moment later. */
    private static boolean shiftTime(ServerLevel level, ServerPlayer player) {
        if (!level.isBrightOutside()) {
            return false; // already dark
        }
        MinecraftServer server = level.getServer();
        // 26.x moved the time of day into "world clocks"; the vanilla command is the stable way to change it
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set night");
        sound(level, player.getX(), player.getY(), player.getZ(), ModSounds.GLITCH, 0.8F, 0.7F);
        send(player, JumpscarePayload.SOFT);
        later(player, 60, () -> trigger(player, HauntEvent.WATCH));
        return true;
    }

    private static boolean thunder(ServerLevel level, ServerPlayer player) {
        RandomSource r = level.getRandom();
        double angle = r.nextDouble() * Math.PI * 2;
        double dist = 40 + r.nextDouble() * 20;
        sound(level, player.getX() + Math.cos(angle) * dist, player.getY(), player.getZ() + Math.sin(angle) * dist,
                SoundEvents.LIGHTNING_BOLT_THUNDER, 4.0F, 0.6F + r.nextFloat() * 0.3F);
        return true;
    }

    private static boolean darkness(ServerLevel level, ServerPlayer player) {
        player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200, 0, false, false));
        sound(level, player.getX(), player.getY(), player.getZ(), ModSounds.HEARTBEAT, 0.9F, 0.9F);
        if (level.getRandom().nextInt(100) < 40) {
            later(player, 100, () -> trigger(player, HauntEvent.WATCH));
        }
        return true;
    }

    // --- context: cave / house / open air ---

    /** Underground: no open sky above and well below sea level. */
    private static boolean isCave(ServerLevel level, ServerPlayer player) {
        return !level.canSeeSky(player.blockPosition()) && player.getBlockY() < 50;
    }

    /** Enclosed space with at least two "lived-in" blocks close by (bed, door, crafting table, furnace, chest). */
    private static boolean isHouse(ServerLevel level, ServerPlayer player) {
        BlockPos c = player.blockPosition();
        if (level.canSeeSky(c)) {
            return false;
        }
        int found = 0;
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-6, -3, -6), c.offset(6, 3, 6))) {
            BlockState s = level.getBlockState(pos);
            if (s.is(BlockTags.BEDS) || s.is(BlockTags.DOORS) || s.is(Blocks.CRAFTING_TABLE)
                    || s.is(Blocks.FURNACE) || s.is(Blocks.CHEST)) {
                if (++found >= 2) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Mood sound for where the player is: house (terror) > cave > above ground. */
    private static void playAmbience(ServerLevel level, ServerPlayer player) {
        SoundEvent ambience = isHouse(level, player) ? ModSounds.AMBIENCE_HOUSE
                : isCave(level, player) ? ModSounds.AMBIENCE_CAVE : ModSounds.AMBIENCE_SURFACE;
        sound(level, player.getX(), player.getY(), player.getZ(), ambience, 1.0F, 1.0F);
    }

    /** A random cave sound effect 8-20 blocks away (only when underground). */
    private static boolean caveSfx(ServerLevel level, ServerPlayer player) {
        if (!isCave(level, player)) {
            return false;
        }
        RandomSource r = level.getRandom();
        double angle = r.nextDouble() * Math.PI * 2;
        double dist = 8 + r.nextDouble() * 12;
        sound(level, player.getX() + Math.cos(angle) * dist, player.getY() + r.nextInt(5) - 2, player.getZ() + Math.sin(angle) * dist,
                ModSounds.CAVE_SFX, 1.2F, 0.9F + r.nextFloat() * 0.2F);
        return true;
    }

    // --- sounds ---

    private static boolean ambient(ServerLevel level, ServerPlayer player) {
        RandomSource r = level.getRandom();
        double angle = r.nextDouble() * Math.PI * 2;
        double dist = 6 + r.nextDouble() * 8;
        double x = player.getX() + Math.cos(angle) * dist;
        double z = player.getZ() + Math.sin(angle) * dist;
        int pick = r.nextInt(10);
        if (pick < 3) {
            sound(level, x, player.getY(), z, ModSounds.DRONE, 0.8F, 0.9F + r.nextFloat() * 0.2F);
        } else if (pick < 5) {
            sound(level, x, player.getY(), z, ModSounds.HEARTBEAT, 0.8F, 0.9F + r.nextFloat() * 0.2F);
        } else if (pick < 8) {
            sound(level, x, player.getY(), z, ModSounds.WHISPER, 0.9F, 0.9F + r.nextFloat() * 0.2F);
        } else if (pick < 9) {
            sound(level, player.getX() + Math.cos(angle) * 30, player.getY(), player.getZ() + Math.sin(angle) * 30,
                    ModSounds.BELL, 2.0F, 0.9F);
        } else {
            sound(level, player.getX() + Math.cos(angle) * 36, player.getY(), player.getZ() + Math.sin(angle) * 36,
                    ModSounds.SCREAM_FAR, 2.5F, 0.9F);
        }
        return true;
    }

    /** Eight steps closing in from behind (using the sound of the floor you stand on), then nothing. */
    private static boolean footsteps(ServerLevel level, ServerPlayer player) {
        Vec3 back = behind(player);
        if (back.equals(Vec3.ZERO)) {
            return false;
        }
        Vec3 side = new Vec3(-back.z, 0, back.x).scale((level.getRandom().nextDouble() - 0.5) * 3.0);
        Vec3 start = player.position();
        for (int i = 0; i < 8; i++) {
            double d = 11.0 - i;
            Vec3 at = start.add(back.scale(d)).add(side.scale(d / 11.0));
            later(player, 10 + i * 9, () -> {
                SoundType type = level.getBlockState(player.blockPosition().below()).getSoundType();
                level.playSound(null, at.x, start.y, at.z, type.getStepSound(), SoundSource.PLAYERS,
                        type.getVolume() * 0.9F, type.getPitch() * 0.85F);
            });
        }
        return true;
    }

    private static boolean knock(ServerLevel level, ServerPlayer player) {
        RandomSource r = level.getRandom();
        double angle = r.nextDouble() * Math.PI * 2;
        double dist = 3 + r.nextDouble() * 4;
        sound(level, player.getX() + Math.cos(angle) * dist, player.getY() + 1, player.getZ() + Math.sin(angle) * dist,
                ModSounds.KNOCK, 1.3F, 0.95F + r.nextFloat() * 0.1F);
        return true;
    }

    private static boolean breath(ServerLevel level, ServerPlayer player) {
        Vec3 back = behind(player);
        if (back.equals(Vec3.ZERO)) {
            return false;
        }
        Vec3 at = player.getEyePosition().add(back.scale(1.6));
        sound(level, at.x, at.y, at.z, ModSounds.BREATH, 1.0F, 0.9F);
        return true;
    }

    /** A vanilla mob sound right behind you - with nothing there. */
    private static boolean fakeMob(ServerLevel level, ServerPlayer player) {
        Vec3 back = behind(player);
        if (back.equals(Vec3.ZERO)) {
            return false;
        }
        SoundEvent[] pool = {SoundEvents.CREEPER_PRIMED, SoundEvents.ZOMBIE_AMBIENT,
                SoundEvents.SKELETON_AMBIENT, SoundEvents.ENDERMAN_STARE};
        SoundEvent s = pool[level.getRandom().nextInt(pool.length)];
        Vec3 at = player.position().add(back.scale(3.0 + level.getRandom().nextDouble() * 2.0));
        level.playSound(null, at.x, at.y, at.z, s, SoundSource.HOSTILE, 1.0F, 0.9F + level.getRandom().nextFloat() * 0.2F);
        return true;
    }

    // --- chat ---

    private static final String[] LINES = {
            "behind you", "i see you", "don't look", "you can't leave", "kamu sendirian?",
            "dia di belakangmu", "nice base", "why did you stop", "turn around"
    };

    private static boolean chat(ServerPlayer player) {
        String line = LINES[player.getRandom().nextInt(LINES.length)];
        player.sendSystemMessage(Component.literal("<Herobrine> " + line));
        return true;
    }

    private static boolean fakeJoin(ServerPlayer player) {
        player.sendSystemMessage(Component.translatable("multiplayer.player.joined", "Herobrine").withStyle(ChatFormatting.YELLOW));
        if (player.getRandom().nextInt(4) == 0) {
            later(player, 20 * 8, () -> player.sendSystemMessage(
                    Component.translatable("multiplayer.player.left", "Herobrine").withStyle(ChatFormatting.YELLOW)));
        }
        return true;
    }
}
