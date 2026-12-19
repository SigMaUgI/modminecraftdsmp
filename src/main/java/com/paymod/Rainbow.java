package com.paymod;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

public final class Rainbow {
    private Rainbow() {}

    public static int color(double t) {
        float h = (float) (t - Math.floor(t));
        return 0xFF000000 | Mth.hsvToRgb(h, 0.85f, 1f);
    }

    /** Animated rainbow colour for the i-th character. */
    public static int at(int i) {
        return color(System.currentTimeMillis() / 1800.0 - i * 0.045);
    }

    public static int width(Font f, String s, float scale) {
        return (int) (f.width(s) * scale);
    }

    public static void draw(GuiGraphicsExtractor g, Font f, String s, int x, int y, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        int cx = 0;
        for (int i = 0; i < s.length(); i++) {
            String c = String.valueOf(s.charAt(i));
            g.text(f, c, cx, 0, at(i), true);
            cx += f.width(c);
        }
        g.pose().popMatrix();
    }

    public static void drawCentered(GuiGraphicsExtractor g, Font f, String s, int cx, int y, float scale) {
        draw(g, f, s, cx - width(f, s, scale) / 2, y, scale);
    }
}
