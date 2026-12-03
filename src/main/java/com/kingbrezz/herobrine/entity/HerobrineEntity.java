package com.kingbrezz.herobrine.entity;

import com.kingbrezz.herobrine.HerobrineConfig;
import com.kingbrezz.herobrine.ModSounds;
import com.kingbrezz.herobrine.haunt.HauntDirector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Herobrine. He only exists while haunting one specific player (the "target"):
 * <ul>
 *   <li>WATCH  - stands far away and stares. Meet his eyes and he teleports in front of you with an Enderman
 *                death sound and vanishes at once; you get Darkness + Nausea (3 s) and Wither (4 s).
 *                Approach him and he just vanishes.</li>
 *   <li>AMBUSH - appears right behind the player; the moment they turn around: jumpscare.</li>
 *   <li>RUSH   - sprints at the player, tearing blocks out of the way, then jumpscare.</li>
 *   <li>MINE   - waits in a hidden 1x2 chamber behind a 1-block wall of a tunnel the player is digging. When the wall
 *                opens and he is seen: 2 seconds later he vanishes and the player gets Darkness (3 s).</li>
 *   <li>STALK  - only moves while you are NOT looking at him, a few blocks at a time. Look at him and he freezes.</li>
 * </ul>
 * All logic is server side. He is never saved to disk and cannot be hurt: any hit makes him vanish.
 */
public class HerobrineEntity extends PathfinderMob {
    public enum Mode {WATCH, AMBUSH, RUSH, STALK, MINE}

    /** Hard cap of blocks one rush may destroy. */
    private static final int MAX_BREAKS = 48;

    private Mode mode = Mode.WATCH;
    private UUID targetId;
    private int life = 600;
    private int lived = 0;
    private int stare = 0;
    private int stareLimit = 30;
    private int closeVanish = 14;
    private int broken = 0;
    private int stalkCooldown = 40;
    private int stalkFrozen = 0;
    /** MINE mode: -1 while the wall is closed, then counts ticks since he was uncovered. */
    private int mineSeen = -1;

    public HerobrineEntity(EntityType<? extends HerobrineEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired(); // we manage his lifetime ourselves, vanilla despawn rules must not interfere
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.55)
                .add(Attributes.FOLLOW_RANGE, 64.0);
    }

    /** Called by the director right before the entity is added to the world. */
    public void begin(ServerPlayer target, Mode mode) {
        this.targetId = target.getUUID();
        this.mode = mode;
        var r = this.getRandom();
        switch (mode) {
            case WATCH -> {
                life = 20 * (35 + r.nextInt(40));    // 35-75 s
                stareLimit = 6 + r.nextInt(30);      // vanishes after 0.3-1.8 s of eye contact
                closeVanish = 12 + r.nextInt(6);     // or when approached
            }
            case AMBUSH -> life = 20 * (12 + r.nextInt(10));
            case RUSH -> life = 20 * 14;
            case STALK -> life = 20 * 90;
            case MINE -> life = 20 * 60 * 4;   // gives up after 4 minutes if the player never opens the wall
        }
        faceTarget(target);
    }

    public UUID getTargetId() {
        return targetId;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            return;
        }
        ServerLevel level = (ServerLevel) this.level();
        ServerPlayer player = findPlayer(level);
        if (player == null) {
            this.discard();
            return;
        }
        lived++;
        if (--life <= 0) {
            vanish(player, false);
            return;
        }
        faceTarget(player);
        switch (mode) {
            case WATCH -> tickWatch(level, player);
            case AMBUSH -> tickAmbush(player);
            case RUSH -> tickRush(level, player);
            case STALK -> tickStalk(level, player);
            case MINE -> tickMine(player);
        }
    }

    private ServerPlayer findPlayer(ServerLevel level) {
        if (targetId == null) {
            return null;
        }
        Player p = level.getPlayerByUUID(targetId);
        if (p instanceof ServerPlayer sp && sp.isAlive() && !sp.isSpectator()) {
            return sp;
        }
        return null;
    }

    // ───────────────────────────── behaviours ─────────────────────────────

    private void tickWatch(ServerLevel level, ServerPlayer player) {
        if (lived < 5) {
            return;
        }
        if (isSeenBy(player, 0.965)) {           // ~15 degrees around the crosshair
            stare++;
        } else if (stare > 0 && (lived & 3) == 0) {
            stare--;
        }
        if (stare >= stareLimit) {
            blinkInFront(level, player);         // eye contact: he is suddenly right in front of you
        } else if (this.distanceTo(player) < closeVanish) {
            vanish(player, true);
        }
    }

    private void tickAmbush(ServerPlayer player) {
        if (lived < 20) {
            return;
        }
        if (isSeenBy(player, 0.55)) {            // they turned around (even only partly)
            scare(player);
        }
    }

    private void tickRush(ServerLevel level, ServerPlayer player) {
        this.getMoveControl().setWantedPosition(player.getX(), player.getY(), player.getZ(), 1.0);
        breakAhead(level, player);
        if (this.distanceTo(player) < 2.6F) {
            scare(player);
        }
    }

    /** Hidden behind the wall; 2 s after the player breaks through and sees him he vanishes and the lights go out. */
    private void tickMine(ServerPlayer player) {
        if (this.distanceTo(player) > 48.0F) {
            this.discard();                      // the player went elsewhere
            return;
        }
        if (mineSeen < 0) {
            if (lived > 10 && this.distanceTo(player) < 10.0F && player.hasLineOfSight(this)) {
                mineSeen = 0;                    // the wall is open: eye contact
            }
            return;
        }
        if (++mineSeen >= 40) {
            HauntDirector.darknessEffect(player, 3);
            vanish(player, true);
        }
    }

    /** Spawn-egg use: he will not run away when the player walks up to him. */
    public void disableApproachVanish() {
        closeVanish = 0;
    }

    /** Weeping-angel style: frozen while watched, creeps closer in jumps while unseen. */
    private void tickStalk(ServerLevel level, ServerPlayer player) {
        if (isSeenBy(player, 0.80)) {
            stalkFrozen++;
            if (stalkFrozen > 40 && this.distanceTo(player) < 12.0F) {
                blinkInFront(level, player);     // stared at him up close: he jumps in your face
            }
            return;
        }
        stalkFrozen = 0;
        if (--stalkCooldown > 0) {
            return;
        }
        stalkCooldown = 25 + this.getRandom().nextInt(25);
        stepCloser(level, player, 3.0 + this.getRandom().nextDouble() * 2.0);
        if (this.distanceTo(player) < 5.5F) {
            scare(player);
        }
    }

    private void stepCloser(ServerLevel level, ServerPlayer player, double step) {
        double dx = player.getX() - this.getX();
        double dz = player.getZ() - this.getZ();
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < step + 1.0) {
            return;
        }
        double nx = this.getX() + dx / len * step;
        double nz = this.getZ() + dz / len * step;
        int by = Mth.floor(this.getY());
        for (int y = by + 2; y >= by - 3; y--) {
            BlockPos feet = new BlockPos(Mth.floor(nx), y, Mth.floor(nz));
            if (HauntDirector.canStand(level, feet)) {
                this.setPos(feet.getX() + 0.5, y, feet.getZ() + 0.5);
                return;
            }
        }
    }

    /**
     * Eye contact: he teleports 1.8-2.6 blocks in front of the player and vanishes in the same tick
     * (Enderman death sound + portal particles there), and the player is cursed with
     * Darkness + Nausea (3 s) and Wither (4 s). No free spot in front -> same thing where he stands.
     */
    private void blinkInFront(ServerLevel level, ServerPlayer player) {
        level.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0, this.getZ(), 30, 0.3, 0.9, 0.3, 0.5);
        teleportInFrontOf(level, player);
        deathEffect(level);
        HauntDirector.curse(player);
        this.discard();
    }

    private boolean teleportInFrontOf(ServerLevel level, ServerPlayer player) {
        double yaw = Math.toRadians(player.getYRot());
        double fx = -Math.sin(yaw);   // Minecraft: yaw 0 = south (+z), 90 = west (-x)
        double fz = Math.cos(yaw);
        int py = Mth.floor(player.getY());
        for (double dist : new double[]{2.6, 2.2, 1.8}) {
            int bx = Mth.floor(player.getX() + fx * dist);
            int bz = Mth.floor(player.getZ() + fz * dist);
            for (int y = py + 2; y >= py - 2; y--) {
                BlockPos feet = new BlockPos(bx, y, bz);
                if (HauntDirector.canStand(level, feet)) {
                    this.setPos(bx + 0.5, y, bz + 0.5);
                    this.setDeltaMovement(Vec3.ZERO);
                    return true;
                }
            }
        }
        return false;
    }

    /** Enderman death sound (the game's own sound) + a burst of purple portal particles where he stands. */
    private void deathEffect(ServerLevel level) {
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.ENDERMAN_DEATH, SoundSource.HOSTILE, 1.2F, 0.8F + this.getRandom().nextFloat() * 0.2F);
        level.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0, this.getZ(), 60, 0.3, 0.9, 0.3, 0.7);
    }

    private void scare(ServerPlayer player) {
        HauntDirector.jumpscare(player);
        this.discard();
    }

    private void vanish(ServerPlayer player, boolean audible) {
        if (audible) {
            this.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.STATIC, SoundSource.AMBIENT, 0.5F, 0.8F + this.getRandom().nextFloat() * 0.4F);
        }
        this.discard();
    }

    // ───────────────────────────── helpers ─────────────────────────────

    private void faceTarget(Player p) {
        double dx = p.getX() - this.getX();
        double dz = p.getZ() - this.getZ();
        double dy = p.getEyeY() - this.getEyeY();
        float yaw = (float) (Mth.atan2(dz, dx) * 57.2957763671875) - 90.0F;
        float pitch = (float) (-(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 57.2957763671875));
        this.setYRot(yaw);
        this.setYHeadRot(yaw);
        this.setYBodyRot(yaw);
        this.setXRot(pitch);
    }

    /** True when the player's crosshair is within the cone (dot product) and there is a clear line of sight. */
    private boolean isSeenBy(Player p, double minDot) {
        Vec3 look = p.getLookAngle().normalize();
        Vec3 to = new Vec3(this.getX() - p.getX(), this.getEyeY() - p.getEyeY(), this.getZ() - p.getZ());
        double len = to.length();
        if (len < 1.0E-4) {
            return true;
        }
        return look.dot(to.scale(1.0 / len)) > minDot && p.hasLineOfSight(this);
    }

    /** Never touches bedrock-like blocks, containers, obsidian-grade blocks or fluids. */
    public static boolean isBreakable(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) {
            return false;
        }
        float hardness = state.getDestroySpeed(level, pos);
        return hardness >= 0.0F && hardness <= 20.0F;
    }

    /** Clears a 1x3 corridor in front of him so nothing stops the rush. */
    private void breakAhead(ServerLevel level, ServerPlayer player) {
        if (broken >= MAX_BREAKS || !HerobrineConfig.get().blockBreaking) {
            return;
        }
        double dx = player.getX() - this.getX();
        double dz = player.getZ() - this.getZ();
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 0.001) {
            return;
        }
        dx /= len;
        dz /= len;
        for (int step = 1; step <= 2; step++) {
            BlockPos base = BlockPos.containing(this.getX() + dx * step * 0.9, this.getY(), this.getZ() + dz * step * 0.9);
            for (int dy = 0; dy < 3; dy++) {
                if (broken >= MAX_BREAKS) {
                    return;
                }
                BlockPos pos = base.above(dy);
                if (isBreakable(level, pos)) {
                    level.destroyBlock(pos, false, this);
                    broken++;
                }
            }
        }
    }

    // ───────────────────────────── vanilla overrides ─────────────────────────────

    /** Hitting him just makes him disappear (/kill still works). */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypes.GENERIC_KILL)) {
            return super.hurtServer(level, source, amount);
        }
        this.discard();
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }
}
