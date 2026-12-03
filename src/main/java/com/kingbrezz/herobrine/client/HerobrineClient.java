package com.kingbrezz.herobrine.client;

import com.kingbrezz.herobrine.HerobrineMod;
import com.kingbrezz.herobrine.entity.ModEntities;
import com.kingbrezz.herobrine.network.JumpscarePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.entity.EntityRenderers;

/** Client entrypoint: renderer, jumpscare overlay, title screen details. Minecraft 26.2. */
public class HerobrineClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRenderers.register(ModEntities.HEROBRINE, HerobrineRenderer::new);

        ClientPlayNetworking.registerGlobalReceiver(JumpscarePayload.TYPE,
                (payload, context) -> JumpscareOverlay.trigger(payload.kind()));

        // in-game HUD
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, HerobrineMod.id("jumpscare"),
                (graphics, deltaTracker) -> JumpscareOverlay.render(graphics));

        // on top of every screen too (inventory, chat, pause menu...), so the scare can't be hidden by opening one
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, tickDelta) ->
                    JumpscareOverlay.render(graphics));
            if (screen instanceof TitleScreen) {
                ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, tickDelta) ->
                        TitleEyes.render(graphics, s.width, s.height, mouseX, mouseY));
            }
        });
    }
}
