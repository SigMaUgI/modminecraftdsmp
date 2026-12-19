package com.paymod;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Top-right donation notifications. The bigger the donation, the bigger and flashier the toast. */
public final class Toasts {
    private record Toast(String user, long amount, long start, int tier) {}

    private static final List<Toast> ACTIVE = new ArrayList<>();

    private Toasts() {}

    public static int tier(long amount) {
        if (amount >= 25_000_000L) return 4;
        if (amount >= 10_000_000L) return 3;
        if (amount >= 5_000_000L) return 2;
        return 1;
    }

    public static void add(String user, long amount) {
        int t = tier(amount);
        ACTIVE.add(new Toast(user, amount, System.currentTimeMillis(), t));
        var mc = Minecraft.getInstance();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 0.8f + t * 0.2f));
        if (t >= 3) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f));
    }

    public static void render(GuiGraphicsExtractor g) {
        long now = System.currentTimeMillis();
        ACTIVE.removeIf(t -> now - t.start > holdMs(t) + 900);
        Font f = Minecraft.getInstance().font;
        int W = g.guiWidth();
        int y = 6;
        for (Toast t : ACTIVE) {
            int w = 170 + t.tier * 20;
            int h = 40 + t.tier * 4;
            long age = now - t.start;
            double slide;
            if (age < 450) slide = easeOut(age / 450.0);
            else if (age > holdMs(t) + 450) slide = 1 - easeOut((age - holdMs(t) - 450) / 450.0);
            else slide = 1;
            int x = (int) (W - w - 6 + (1 - slide) * (w + 12));
            drawToast(g, f, t, x, y, w, h, now);
            y += h + 5;
        }
    }

    private static long holdMs(Toast t) { return 4000 + t.tier * 1000L; }

    private static double easeOut(double x) { return 1 - Math.pow(1 - Math.min(1, Math.max(0, x)), 3); }

    private static void drawToast(GuiGraphicsExtractor g, Font f, Toast t, int x, int y, int w, int h, long now) {
        int border = switch (t.tier) {
            case 1 -> 0xFFFFD700;
            case 2 -> 0xFF4AEDD9;
            default -> Rainbow.color(now / 1200.0);
        };
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, border);
        g.fillGradient(x, y, x + w, y + h, 0xF0181028, 0xF00A0610);

        g.enableScissor(x, y, x + w, y + h);
        int sweep = (int) ((now / 6) % (w + 80)) - 40;
        g.fillGradient(x + sweep, y, x + sweep + 18, y + h, 0x00FFFFFF, 0x30FFFFFF);
        if (t.tier >= 2) {
            for (int i = 0; i < 6 + t.tier * 3; i++) {
                long seed = i * 7919L + (now / 280);
                int sx = x + (int) (Math.abs(seed * 31) % w);
                int sy = y + (int) (Math.abs(seed * 17) % h);
                g.fill(sx, sy, sx + 2, sy + 2, 0xFFFFF4A0);
            }
        }
        g.disableScissor();

        int head = h - 12;
        Heads.draw(g, t.user, x + 6, y + 6, head);
        int tx = x + head + 14;
        String title = t.tier >= 4 ? "MEGA DONATION!!" : t.tier >= 3 ? "HUGE DONATION!" : "NEW DONATION!";
        Rainbow.draw(g, f, title, tx, y + 5, 0.9f);
        g.text(f, t.user, tx, y + 17, 0xFFFFFFFF, true);
        float s = 1.4f + t.tier * 0.1f;
        String amt = "$" + Donations.fmt(t.amount);
        if (t.tier >= 3) Rainbow.draw(g, f, amt, tx, y + 29, s);
        else {
            g.pose().pushMatrix();
            g.pose().translate(tx, y + 29);
            g.pose().scale(s, s);
            g.text(f, amt, 0, 0, t.tier == 2 ? 0xFF4AEDD9 : 0xFFFFD700, true);
            g.pose().popMatrix();
        }
    }
}
