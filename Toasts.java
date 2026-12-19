package com.paymod;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Top-right donation notifications. The more money, the bigger and flashier. */
public final class Toasts {
    private record Toast(String user, long amount, long start, int tier) {}

    private static final List<Toast> ACTIVE = new ArrayList<>();

    private Toasts() {}

    public static int tier(long a) {
        if (a >= 1_000_000_000L) return 5;
        if (a >= 100_000_000L) return 4;
        if (a >= 25_000_000L) return 3;
        if (a >= 5_000_000L) return 2;
        return 1;
    }

    public static void add(String user, long amount) {
        int t = tier(amount);
        ACTIVE.add(new Toast(user, amount, System.currentTimeMillis(), t));
        if (!Config.d.toastSound) return;
        var mc = Minecraft.getInstance();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 0.8f + t * 0.15f));
        if (t >= 3) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f));
        if (t >= 4) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1f));
    }

    private static long holdMs(Toast t) { return 4200 + t.tier * 900L; }

    private static double clamp01(double v) { return Math.max(0, Math.min(1, v)); }

    private static double easeOutBack(double x) {
        double c1 = 1.70158, c3 = c1 + 1, k = x - 1;
        return 1 + c3 * k * k * k + c1 * k * k;
    }

    private static double easeOutCubic(double x) { return 1 - Math.pow(1 - clamp01(x), 3); }

    private static int accent(int tier, long now) {
        return switch (tier) {
            case 1 -> 0xFFFFC83D;
            case 2 -> 0xFF4AEDD9;
            case 3 -> 0xFFB44CFF;
            default -> Rainbow.color(now / 1500.0);
        };
    }

    public static void render(GuiGraphicsExtractor g) {
        long now = System.currentTimeMillis();
        ACTIVE.removeIf(t -> now - t.start > holdMs(t) + 1100);
        if (ACTIVE.isEmpty()) return;
        Font f = Minecraft.getInstance().font;
        int W = g.guiWidth();
        int y = 8;
        for (Toast t : ACTIVE) {
            int w = 196 + t.tier * 14;
            int h = 50 + t.tier * 4;
            long age = now - t.start;
            double slide;
            if (age < 600) slide = easeOutBack(age / 600.0);
            else if (age > holdMs(t) + 600) slide = 1 - Math.pow(clamp01((age - holdMs(t) - 600) / 500.0), 2);
            else slide = 1;
            int x = (int) (W - w - 8 + (1 - slide) * (w + 24));
            draw(g, f, t, x, y, w, h, now, age);
            y += h + 8;
            if (t.tier >= 5 && age < 4500)
                Rainbow.drawCentered(g, f, "ULTRA DONATION", W / 2, 26, 3f);
        }
    }

    private static void draw(GuiGraphicsExtractor g, Font f, Toast t, int x, int y, int w, int h, long now, long age) {
        int acc = accent(t.tier, now);
        int rgb = acc & 0x00FFFFFF;
        // soft glow, pulsing
        int glow = 0x18 + (int) ((Math.sin(now / 250.0) + 1) * 0x0C);
        g.fill(x - 6, y - 6, x + w + 6, y + h + 6, (glow << 24) | rgb);
        if (t.tier >= 4) Fx.rainbowBorder(g, x, y, w, h, 2, now);
        else g.fill(x - 2, y - 2, x + w + 2, y + h + 2, acc);
        g.fillGradient(x, y, x + w, y + h, 0xF02A1A44, 0xF00B0714);
        g.fill(x, y, x + 4, y + h, acc);
        Fx.sheen(g, x, y, w, h, now);
        if (t.tier >= 2) Fx.sparkles(g, x, y, w, h, 8 + t.tier * 3, now);
        if (t.tier >= 4) Fx.confetti(g, x, y - 20, w, h + 40, age, 34);

        int hs = h - 18;
        g.fill(x + 11, y + 9, x + 11 + hs + 4, y + 9 + hs + 4, acc);
        Heads.draw(g, t.user, x + 13, y + 11, hs);
        int tx = x + hs + 24;
        String title = t.tier >= 5 ? "ULTRA DONATION" : t.tier >= 4 ? "MEGA DONATION" : t.tier >= 3 ? "HUGE DONATION" : "NEW DONATION";
        g.text(f, title, tx, y + 9, acc, true);
        g.text(f, t.user, tx, y + 21, 0xFFFFFFFF, true);
        long shown = (long) (t.amount * easeOutCubic(age / 1000.0));
        Money.draw(g, f, shown, tx, y + 33, 1.5f + t.tier * 0.12f, 0xFFFFFFFF);

        double frac = 1 - clamp01((age - 600) / (double) holdMs(t));
        g.fill(x + 4, y + h - 3, x + 4 + (int) ((w - 4) * frac), y + h, acc);
    }
}
