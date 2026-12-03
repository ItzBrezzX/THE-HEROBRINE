package com.kingbrezz.herobrine.client;

import com.kingbrezz.herobrine.HerobrineMod;
import com.kingbrezz.herobrine.ModSounds;
import com.kingbrezz.herobrine.network.JumpscarePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;

import java.util.concurrent.ThreadLocalRandom;

/** Screen effects: full-screen face, static flicker and the fake .exe error dialog. Time based, not tick based. */
public final class JumpscareOverlay {
    private static final Identifier FACE = HerobrineMod.id("textures/gui/jumpscare.png");
    private static final long FULL_MS = 1500;
    private static final long SOFT_MS = 450;
    private static final long ERROR_MS = 4200;

    private static long start = -1;
    private static long length;
    private static int kind;

    private JumpscareOverlay() {
    }

    public static void trigger(int k) {
        kind = k;
        start = System.currentTimeMillis();
        var sounds = Minecraft.getInstance().getSoundManager();
        switch (k) {
            case JumpscarePayload.FULL -> {
                length = FULL_MS;
                sounds.play(SimpleSoundInstance.forUI(ModSounds.JUMPSCARE, 1.0F, 1.0F));
            }
            case JumpscarePayload.ERROR -> {
                length = ERROR_MS;
                sounds.play(SimpleSoundInstance.forUI(ModSounds.GLITCH, 0.9F, 1.0F));
            }
            default -> {
                length = SOFT_MS;
                sounds.play(SimpleSoundInstance.forUI(ModSounds.STATIC, 0.8F, 0.7F));
            }
        }
    }

    public static void render(GuiGraphicsExtractor g) {
        if (start < 0) {
            return;
        }
        long e = System.currentTimeMillis() - start;
        if (e >= length) {
            start = -1;
            return;
        }
        var window = Minecraft.getInstance().getWindow();
        int w = window.getGuiScaledWidth();
        int h = window.getGuiScaledHeight();
        switch (kind) {
            case JumpscarePayload.FULL -> drawFull(g, e, w, h);
            case JumpscarePayload.ERROR -> drawError(g, e, w, h);
            default -> drawSoft(g, e, w, h);
        }
    }

    private static void drawFull(GuiGraphicsExtractor g, long e, int w, int h) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        // 0-60 ms: black frame. 60-200 ms: face strobes on/off. then solid, shaking, creeping closer. last 400 ms: fade to black.
        g.fill(0, 0, w, h, 0xFF000000);
        if (e < 60 || (e < 200 && ((e / 40) & 1) == 1)) {
            return;
        }
        float zoom = 1.05F + 0.14F * (e - 60) / 1000F;
        float amp = Math.max(2F, 14F - (e - 60) / 90F);
        int size = (int) (Math.max(w, h) * zoom);
        int x = (w - size) / 2 + (int) ((rnd.nextFloat() - 0.5F) * 2F * amp);
        int y = (h - size) / 2 + (int) ((rnd.nextFloat() - 0.5F) * 2F * amp);
        g.blit(RenderPipelines.GUI_TEXTURED, FACE, x, y, 0, 0, size, size, 256, 256, 256, 256);
        // blood-red tint that pulses with the shake
        g.fill(0, 0, w, h, ((40 + rnd.nextInt(30)) << 24) | 0xFF0000);
        if (e > FULL_MS - 400) {
            float out = 1F - Math.max(0F, (FULL_MS - e) / 400F);
            g.fill(0, 0, w, h, ((int) (out * 255) << 24));
        }
    }

    private static void drawSoft(GuiGraphicsExtractor g, long e, int w, int h) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        float fade = 1F - (float) e / SOFT_MS;
        for (int i = 0; i < 14; i++) { // flickering grey bars, like a bad signal
            int y = rnd.nextInt(h);
            int bh = 1 + rnd.nextInt(Math.max(2, h / 24));
            int grey = 40 + rnd.nextInt(160);
            int a = (int) (fade * (30 + rnd.nextInt(70)));
            g.fill(0, y, w, Math.min(h, y + bh), (a << 24) | (grey << 16) | (grey << 8) | grey);
        }
        g.fill(0, 0, w, h, ((int) (fade * 60) << 24));
    }

    /** A grey "Windows 98" error box: "The Herobrine has stopped working", then the signal breaks. */
    private static void drawError(GuiGraphicsExtractor g, long e, int w, int h) {
        Font font = Minecraft.getInstance().font;
        int bw = 200;
        int bh = 76;
        int x = (w - bw) / 2;
        int y = (h - bh) / 2;
        g.fill(0, 0, w, h, 0x66000000);
        g.fill(x - 1, y - 1, x + bw + 1, y + bh + 1, 0xFF000000);
        g.fill(x, y, x + bw, y + bh, 0xFFC0C0C0);
        g.fill(x + 2, y + 2, x + bw - 2, y + 13, 0xFF000080);
        g.text(font, "The Herobrine", x + 5, y + 4, 0xFFFFFFFF, false);
        g.text(font, "The Herobrine has stopped working.", x + 10, y + 22, 0xFF000000, false);
        g.text(font, "He is behind you.", x + 10, y + 34, 0xFF000000, false);
        int bx = x + bw / 2 - 20;
        g.fill(bx, y + 52, bx + 40, y + 68, 0xFF000000);
        g.fill(bx + 1, y + 53, bx + 39, y + 67, 0xFFC0C0C0);
        g.text(font, "OK", bx + 15, y + 56, 0xFF000000, false);
        if (e > ERROR_MS - 700) { // the signal breaks
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            for (int i = 0; i < 10; i++) {
                int yy = rnd.nextInt(h);
                int grey = 30 + rnd.nextInt(200);
                g.fill(0, yy, w, Math.min(h, yy + 1 + rnd.nextInt(6)), (0x90 << 24) | (grey << 16) | (grey << 8) | grey);
            }
        }
    }
}
