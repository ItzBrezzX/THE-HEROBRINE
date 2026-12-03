package com.kingbrezz.herobrine.command;

import com.kingbrezz.herobrine.HerobrineConfig;
import com.kingbrezz.herobrine.haunt.HauntDirector;
import com.kingbrezz.herobrine.haunt.HauntEvent;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;

import java.util.Locale;

/**
 * /herobrine <event>      run one event on yourself (watch, ambient, footsteps, torches, knock, chat, fake_join,
 *                         breath, doors, fake_mob, time, thunder, stalk, darkness, behind, fake_error, rush, jumpscare)
 * /herobrine clear        remove every Herobrine in this dimension
 * /herobrine config enabled <true|false> | breaking <true|false> | ambience <true|false> | intensity <10-1000>
 */
public final class HerobrineCommand {
    private HerobrineCommand() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("herobrine")
                    .requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_MODERATOR));

            for (HauntEvent event : HauntEvent.values()) {
                String name = event.name().toLowerCase(Locale.ROOT);
                root.then(Commands.literal(name).executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    boolean ok = HauntDirector.trigger(player, event);
                    ctx.getSource().sendSuccess(() -> Component.literal(ok
                            ? "Herobrine: " + name + " (he shows up a few seconds after the omen)"
                            : "Could not run '" + name + "' (no valid spot, it is already night, nothing nearby or config blocks it)."), false);
                    return ok ? 1 : 0;
                }));
            }

            root.then(Commands.literal("clear").executes(ctx -> {
                int n = HauntDirector.clear(ctx.getSource().getLevel());
                ctx.getSource().sendSuccess(() -> Component.literal("Removed " + n + " Herobrine(s)."), false);
                return n;
            }));

            root.then(Commands.literal("config")
                    .then(Commands.literal("enabled").then(Commands.argument("value", BoolArgumentType.bool()).executes(ctx -> {
                        HerobrineConfig.get().enabled = BoolArgumentType.getBool(ctx, "value");
                        HerobrineConfig.save();
                        ctx.getSource().sendSuccess(() -> Component.literal("enabled = " + HerobrineConfig.get().enabled), false);
                        return 1;
                    })))
                    .then(Commands.literal("breaking").then(Commands.argument("value", BoolArgumentType.bool()).executes(ctx -> {
                        HerobrineConfig.get().blockBreaking = BoolArgumentType.getBool(ctx, "value");
                        HerobrineConfig.save();
                        ctx.getSource().sendSuccess(() -> Component.literal("blockBreaking = " + HerobrineConfig.get().blockBreaking), false);
                        return 1;
                    })))
                    .then(Commands.literal("ambience").then(Commands.argument("value", BoolArgumentType.bool()).executes(ctx -> {
                        HerobrineConfig.get().ambience = BoolArgumentType.getBool(ctx, "value");
                        HerobrineConfig.save();
                        ctx.getSource().sendSuccess(() -> Component.literal("ambience = " + HerobrineConfig.get().ambience), false);
                        return 1;
                    })))
                    .then(Commands.literal("intensity").then(Commands.argument("value", IntegerArgumentType.integer(10, 1000)).executes(ctx -> {
                        HerobrineConfig.get().intensity = IntegerArgumentType.getInteger(ctx, "value");
                        HerobrineConfig.save();
                        ctx.getSource().sendSuccess(() -> Component.literal("intensity = " + HerobrineConfig.get().intensity + "%"), false);
                        return 1;
                    }))));

            dispatcher.register(root);
        });
    }
}
