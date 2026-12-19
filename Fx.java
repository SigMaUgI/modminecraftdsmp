package com.paymod;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Shared eye candy. */
public final class Fx {
    private Fx() {}

    public static void rainbowBorder(GuiGraphicsExtractor g, int x, int y, int w, int h, int t, long now) {
        double per = 2.0 * (w + h), base = now / 2200.0;
        for (int i = 0; i < w; i += 3) {
            int e = Math.min(i + 3, w);
            g.fill(x + i, y - t, x + e, y, Rainbow.color(base + i / per));
            g.fill(x + i, y + h, x + e, y + h + t, Rainbow.color(base + (w + h + (w - i)) / per));
        }
        for (int j = 0; j < h; j += 3) {
            int e = Math.min(j + 3, h);
            g.fill(x - t, y + j, x, y + e, Rainbow.color(base + (per - j) / per));
            g.fill(x + w, y + j, x + w + t, y + e, Rainbow.color(base + (w + j) / per));
        }
    }

    /** Soft rainbow curtains hanging from the top of the screen. */
    public static void aurora(GuiGraphicsExtractor g, int W, int H, long now) {
        for (int x = 0; x < W; x += 6) {
            int c = Rainbow.color(now / 3000.0 + x / (double) W * 1.5) & 0x00FFFFFF;
            int wave = (int) (Math.sin(now / 1500.0 + x * 0.02) * 18);
            g.fillGradient(x, 0, x + 6, H / 3 + wave, 0x38000000 | c, c);
        }
    }

    public static void sparkles(GuiGraphicsExtractor g, int x, int y, int w, int h, int n, long now) {
        for (int i = 0; i < n; i++) {
            long s = i * 2654435761L;
            int px = x + (int) Math.floorMod(s >>> 7, (long) Math.max(1, w));
            int py = y + (int) Math.floorMod(s >>> 23, (long) Math.max(1, h));
            double a = (Math.sin(now / 300.0 + i * 1.7) + 1) / 2;
            int col = ((int) (a * 255) << 24) | 0xFFFFFF;
            g.fill(px, py, px + 2, py + 2, col);
            if (a > 0.85) {
                g.fill(px - 2, py, px, py + 2, col);
                g.fill(px + 2, py, px + 4, py + 2, col);
                g.fill(px, py - 2, px + 2, py, col);
                g.fill(px, py + 2, px + 2, py + 4, col);
            }
        }
    }

    public static void sheen(GuiGraphicsExtractor g, int x, int y, int w, int h, long now) {
        g.enableScissor(x, y, x + w, y + h);
        int pos = (int) ((now / 7) % (w + 200)) - 100;
        g.fillGradient(x + pos, y, x + pos + 40, y + h, 0x00FFFFFF, 0x22FFFFFF);
        g.fillGradient(x + pos + 40, y, x + pos + 80, y + h, 0x22FFFFFF, 0x00FFFFFF);
        g.disableScissor();
    }

    /** Falling coloured squares. age = ms since start. */
    public static void confetti(GuiGraphicsExtractor g, int x, int y, int w, int h, long age, int n) {
        if (age > 6000) return;
        for (int i = 0; i < n; i++) {
            long s = i * 2654435761L + 12345L;
            int px = x + (int) Math.floorMod(s >>> 5, (long) Math.max(1, w));
            double speed = 0.04 + (i % 5) * 0.015;
            int py = y - 10 + (int) ((age * speed + Math.floorMod(s >>> 17, 40L)) % (h + 20));
            int col = 0xFF000000 | net.minecraft.util.Mth.hsvToRgb((i * 0.137f) % 1f, 0.85f, 1f);
            g.fill(px, py, px + 3, py + 3, col);
        }
    }
}
