package com.kingbrezz.herobrine.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Random;

/**
 * Title screen easter egg: now and then a pair of white eyes opens in the dark at the edge of the screen,
 * blinks once, and is gone as soon as you move the mouse near them (or after a second or two).
 */
public final class TitleEyes {
    private static final Random RNG = new Random();

    private static long nextAt = -1;
    private static long startedAt = -1;
    private static long duration;
    private static int ex;
    private static int ey;

    private TitleEyes() {
    }

    public static void render(GuiGraphicsExtractor g, int w, int h, int mouseX, int mouseY) {
        long now = System.currentTimeMillis();
        if (nextAt < 0) {
            nextAt = now + 15000 + RNG.nextInt(25000);
        }
        if (startedAt < 0) {
            if (now < nextAt) {
                return;
            }
            startedAt = now;
            duration = 1300 + RNG.nextInt(1200);
            boolean left = RNG.nextBoolean();
            ex = (int) (w * (left ? 0.05 + RNG.nextDouble() * 0.15 : 0.80 + RNG.nextDouble() * 0.15));
            ey = (int) (h * (0.25 + RNG.nextDouble() * 0.50));
        }
        long e = now - startedAt;
        boolean mouseClose = Math.abs(mouseX - ex) < 70 && Math.abs(mouseY - ey) < 50;
        if (e >= duration || mouseClose) {
            startedAt = -1;
            nextAt = now + 20000 + RNG.nextInt(50000);
            return;
        }
        if (e > duration * 0.55 && e < duration * 0.55 + 110) {
            return; // one blink
        }
        float a = Math.min(1F, e / 450F);
        int u = Math.max(1, h / 150);
        int ew = 5 * u;
        int eh = 2 * u;
        int gap = 4 * u;
        drawEye(g, ex, ey, ew, eh, u, a);
        drawEye(g, ex + ew + gap, ey, ew, eh, u, a);
    }

    private static void drawEye(GuiGraphicsExtractor g, int x, int y, int w, int h, int u, float a) {
        g.fill(x - 3 * u, y - 3 * u, x + w + 3 * u, y + h + 3 * u, ((int) (a * 18) << 24) | 0xFFFFFF);
        g.fill(x - u, y - u, x + w + u, y + h + u, ((int) (a * 55) << 24) | 0xFFFFFF);
        g.fill(x, y, x + w, y + h, ((int) (a * 255) << 24) | 0xFFFFFF);
    }
}
