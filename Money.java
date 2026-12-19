package com.paymod;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class Money {
    public static final int GREEN = 0xFF55FF55;

    private Money() {}

    public static int width(Font f, long amount, float s) {
        return (int) ((f.width("$") + f.width(Donations.fmt(amount))) * s);
    }

    /** Green "$" followed by the amount in numColor. */
    public static void draw(GuiGraphicsExtractor g, Font f, long amount, int x, int y, float s, int numColor) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(s, s);
        g.text(f, "$", 0, 0, GREEN, true);
        g.text(f, Donations.fmt(amount), f.width("$"), 0, numColor, true);
        g.pose().popMatrix();
    }

    public static void drawCentered(GuiGraphicsExtractor g, Font f, long amount, int cx, int y, float s, int numColor) {
        draw(g, f, amount, cx - width(f, amount, s) / 2, y, s, numColor);
    }

    public static void text(GuiGraphicsExtractor g, Font f, String str, int x, int y, float s, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(s, s);
        g.text(f, str, 0, 0, color, true);
        g.pose().popMatrix();
    }

    public static void centered(GuiGraphicsExtractor g, Font f, String str, int cx, int y, float s, int color) {
        text(g, f, str, cx - (int) (f.width(str) * s / 2), y, s, color);
    }
}
