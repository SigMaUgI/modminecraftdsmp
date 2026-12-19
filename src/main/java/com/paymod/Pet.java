package com.paymod;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Claudity: a HUD pet at the middle-left of your screen with expressions and a speech bubble. */
public final class Pet {
    public static volatile String mood = "neutral";
    private static volatile String bubble = "";
    private static volatile long bubbleUntil;
    private static volatile boolean thinking;
    private static volatile long lastActive = System.currentTimeMillis();

    private static final Random RNG = new Random();
    private static volatile int animKind;      // 0 none, 1 hop, 2 backflips
    private static volatile int flips = 1;
    private static volatile long animStart, transformUntil, bannerUntil;

    private Pet() {}

    private static String pick(String[] a) { return a[RNG.nextInt(a.length)]; }

    private static final String[] T1 = {
        "yo {u} dropped ${a}, wsg gng", "bro {u} just paid ${a}, appreciate it fr",
        "wsp {u}, thanks for the ${a} bro", "nahh {u} said ${a}, chill"};
    private static final String[] T2 = {
        "NAHH {u} paid ${a}?? chill bro, I'm flipping", "yo gng {u} is cooking with ${a}", "bro {u} threw ${a}, wsg, watch this"};
    private static final String[] T3 = {
        "BRO {u} just paid ${a}!! double backflip, chill gng", "NAHHH ${a} from {u}?? I can't chill rn, wsg"};
    private static final String[] T4 = {
        "NAHHHH {u} PAID ${a}??? GNG I'M TRANSFORMING, STAND BACK BRO", "YO ${a}?!? {u} IS INSANE, ULTRA FORM, WSG"};
    private static final String[] DONE = {
        "ayo that's done, chill gng, you're cooked", "yo bro you actually did it, wsg", "nahh that was clean, easy money gng"};

    /** Reaction to a payment: bigger payment, bigger show. */
    public static void react(String user, long amount) {
        if (!Config.d.claudityOn || !Config.d.petVisible || !Config.d.petReacts) return;
        long now = System.currentTimeMillis();
        String line, m;
        if (amount >= 1_000_000_000L) {
            line = pick(T4); m = "surprised";
            animKind = 2; flips = 3; animStart = now;
            transformUntil = now + 18_000;
            bannerUntil = now + 5_000;
        } else if (amount >= 100_000_000L) {
            line = pick(T3); m = "laughing";
            animKind = 2; flips = 2; animStart = now;
        } else if (amount >= 10_000_000L) {
            line = pick(T2); m = "laughing";
            animKind = 2; flips = 1; animStart = now;
        } else if (amount >= 1_000_000L) {
            line = pick(T1); m = "happy";
            animKind = 1; animStart = now;
        } else return;
        line = line.replace("{u}", user).replace("{a}", Donations.fmt(amount));
        say(line, m);
        Voice.speak(line, m);
    }

    /** A pay game was finished. */
    public static void celebrate() {
        if (!Config.d.claudityOn || !Config.d.petVisible || !Config.d.petReacts) return;
        animKind = 2; flips = 1; animStart = System.currentTimeMillis();
        String line = pick(DONE);
        say(line, "laughing");
        Voice.speak(line, "laughing");
    }

    public static void say(String text, String m) {
        long now = System.currentTimeMillis();
        bubble = text;
        mood = m == null ? "neutral" : m;
        bubbleUntil = now + Math.max(6000, text.length() * 70L);
        thinking = false;
        lastActive = now;
    }

    public static void think(boolean t) {
        thinking = t;
        if (t) lastActive = System.currentTimeMillis();
    }

    private static final int K = 0xFF1A1A1A;

    private static void eye(GuiGraphicsExtractor g, int ex, int y, String m, boolean left, long now) {
        switch (m) {
            case "happy", "laughing" -> {
                g.fill(ex + 1, y + 11, ex + 3, y + 12, K);
                g.fill(ex, y + 12, ex + 4, y + 13, K);
                g.fill(ex, y + 13, ex + 1, y + 15, K);
                g.fill(ex + 3, y + 13, ex + 4, y + 15, K);
            }
            case "sad" -> {
                g.fill(ex, y + 11, ex + 4, y + 17, K);
                int drop = (int) ((now / 120) % 8);
                g.fill(ex + 1, y + 17 + drop, ex + 3, y + 20 + drop, 0xFF55AAFF);
                g.fill(left ? ex : ex - 1, y + 8 + (left ? 0 : 1), left ? ex + 5 : ex + 4, y + 9 + (left ? 1 : 0), K);
            }
            case "angry" -> {
                g.fill(ex, y + 12, ex + 4, y + 16, K);
                g.fill(left ? ex - 1 : ex, y + (left ? 9 : 10), left ? ex + 2 : ex + 5, y + (left ? 10 : 11), K);
                g.fill(left ? ex + 2 : ex - 1, y + (left ? 10 : 9), left ? ex + 5 : ex + 2, y + (left ? 11 : 10), K);
            }
            case "surprised" -> {
                g.fill(ex - 1, y + 10, ex + 5, y + 18, 0xFFFFFFFF);
                g.fill(ex + 1, y + 12, ex + 3, y + 16, K);
            }
            case "thinking" -> {
                g.fill(ex, y + 10, ex + 4, y + 14, K);
                g.fill(ex + 2, y + 10, ex + 3, y + 11, 0xFFFFFFFF);
            }
            case "smug" -> {
                g.fill(ex, y + 14, ex + 4, y + 17, K);
                g.fill(ex - 1, y + 13, ex + 5, y + 14, 0xFFA8472A);
            }
            case "sleepy" -> g.fill(ex, y + 15, ex + 4, y + 16, K);
            default -> g.fill(ex, y + 11, ex + 4, y + 17, K);
        }
    }

    private static void mouth(GuiGraphicsExtractor g, int x, int y, String m, long now) {
        int mx = x + 12, my = y + 22;
        if (Voice.isSpeaking() && (now / 110) % 2 == 0) {
            g.fill(mx + 2, my, mx + 10, my + 6, K);
            g.fill(mx + 3, my + 3, mx + 9, my + 6, 0xFF7A2A1A);
            return;
        }
        switch (m) {
            case "happy" -> {
                g.fill(mx - 1, my - 1, mx + 1, my + 1, K);
                g.fill(mx + 11, my - 1, mx + 13, my + 1, K);
                g.fill(mx + 1, my + 1, mx + 11, my + 3, K);
            }
            case "laughing" -> {
                int open = 5 + (int) (Math.abs(Math.sin(now / 90.0)) * 3);
                g.fill(mx - 1, my - 1, mx + 13, my + open, K);
                g.fill(mx + 2, my + open - 3, mx + 10, my + open, 0xFFFF6B6B);
            }
            case "sad" -> {
                g.fill(mx + 1, my + 1, mx + 11, my + 3, K);
                g.fill(mx - 1, my + 3, mx + 1, my + 5, K);
                g.fill(mx + 11, my + 3, mx + 13, my + 5, K);
            }
            case "angry" -> g.fill(mx, my + 2, mx + 12, my + 4, K);
            case "surprised" -> {
                g.fill(mx + 3, my, mx + 9, my + 7, K);
                g.fill(mx + 4, my + 1, mx + 8, my + 6, 0xFF7A2A1A);
            }
            case "smug" -> {
                g.fill(mx, my + 2, mx + 10, my + 3, K);
                g.fill(mx + 10, my + 1, mx + 13, my + 2, K);
                g.fill(mx + 12, my, mx + 14, my + 1, K);
            }
            case "thinking" -> g.fill(mx + 2, my + 2, mx + 8, my + 3, K);
            case "sleepy" -> g.fill(mx + 4, my + 2, mx + 8, my + 4, K);
            default -> g.fill(mx + 1, my + 2, mx + 11, my + 4, K);
        }
    }

    public static void render(GuiGraphicsExtractor g) {
        if (!Config.d.claudityOn || !Config.d.petVisible) return;
        Minecraft mc = Minecraft.getInstance();
        Font f = mc.font;
        long now = System.currentTimeMillis();
        int W = g.guiWidth(), H = g.guiHeight();
        boolean ultra = now < transformUntil;

        String m = thinking ? "thinking" : (now < bubbleUntil ? mood : (now - lastActive > 90_000 ? "sleepy" : "neutral"));
        double bob = Math.sin(now / 350.0) * 2;
        boolean moving = false;
        var pl = mc.player;
        if (pl != null) {
            var v = pl.getDeltaMovement();
            moving = v.x * v.x + v.z * v.z > 0.0004;
            if (moving) bob = -Math.abs(Math.sin(now / 120.0)) * 4;
            if (!pl.onGround()) bob -= 7;
        }
        double jump = 0, rot = 0;
        long since = now - animStart;
        if (animKind == 1 && since < 550) jump = Math.sin(Math.PI * since / 550.0) * 16;
        else if (animKind == 2) {
            double t = since / 750.0;
            if (t < flips) { double fr = t - Math.floor(t); jump = Math.sin(Math.PI * fr) * 30; rot = -2 * Math.PI * fr; }
        }
        int shake = ultra ? (int) (Math.sin(now / 40.0) * 1.5) : 0;
        int x = 14 + shake, y = (int) (H / 2 - 16 + bob);
        float cx = x + 18, cy = y + 16;
        float sc = ultra ? 1.6f : 1f;

        final int body = ultra ? 0xFFFFC21A : 0xFFD97757, dark = ultra ? 0xFFB07A00 : 0xFFA8472A, light = ultra ? 0xFFFFE27A : 0xFFF0A080;

        g.pose().pushMatrix();
        g.pose().translate(cx, (float) (cy - jump));
        g.pose().rotate((float) rot);
        g.pose().scale(sc, sc);
        g.pose().translate(-cx, -cy);

        if (ultra) {
            for (int k = 0; k < 16; k++) {
                double ang = k * Math.PI / 8 + now / 500.0;
                double len = 30 + Math.sin(now / 120.0 + k) * 6;
                int px = (int) (cx + Math.cos(ang) * len), py = (int) (cy + Math.sin(ang) * len);
                g.fill(px - 2, py - 2, px + 2, py + 2, k % 2 == 0 ? 0xFFFFD700 : 0xFFFFFFFF);
            }
            Fx.sparkles(g, x - 28, y - 28, 92, 92, 20, now);
        }

        g.fill(x + 2, y + 36, x + 34, y + 39, 0x44000000);
        g.fill(x + 16, y - 6, x + 20, y, dark);
        g.fill(x + 7, y - 3, x + 11, y + 1, dark);
        g.fill(x + 25, y - 3, x + 29, y + 1, dark);
        g.fill(x, y, x + 36, y + 32, dark);
        g.fill(x + 2, y + 2, x + 34, y + 30, body);
        g.fill(x + 2, y + 2, x + 34, y + 5, light);
        int step = moving ? (int) ((now / 130) % 2) : 0;
        g.fill(x + 5, y + 32, x + 13, y + 36 + step, dark);
        g.fill(x + 23, y + 32, x + 31, y + 36 + (1 - step), dark);
        if (ultra) {   // crown + glowing eyes
            g.fill(x + 6, y - 12, x + 30, y - 7, 0xFFFFD700);
            g.fill(x + 6, y - 17, x + 10, y - 12, 0xFFFFD700);
            g.fill(x + 16, y - 20, x + 20, y - 12, 0xFFFFD700);
            g.fill(x + 26, y - 17, x + 30, y - 12, 0xFFFFD700);
            g.fill(x + 17, y - 11, x + 19, y - 9, 0xFFE0483A);
            g.fill(x + 6, y + 9, x + 16, y + 19, 0x66FFFFFF);
            g.fill(x + 22, y + 9, x + 32, y + 19, 0x66FFFFFF);
        }
        eye(g, x + 8, y, m, true, now);
        eye(g, x + 24, y, m, false, now);
        mouth(g, x, y, m, now);
        if (m.equals("sleepy")) g.text(f, "z", x + 40, y - 6 - (int) ((now / 200) % 6), 0xFFAAAAFF, true);
        if (m.equals("angry")) { g.fill(x + 4, y + 20, x + 8, y + 22, 0xFFE0483A); g.fill(x + 28, y + 20, x + 32, y + 22, 0xFFE0483A); }
        else if (m.equals("happy") || m.equals("laughing")) { g.fill(x + 4, y + 19, x + 8, y + 21, 0xFFFF9C8A); g.fill(x + 28, y + 19, x + 32, y + 21, 0xFFFF9C8A); }
        g.pose().popMatrix();

        if (now < bannerUntil) {
            Money.centered(g, f, "ULTRA CLAUDITY", W / 2, 50, 2.6f, 0xFFFFD700);
            Fx.sparkles(g, W / 2 - 130, 40, 260, 40, 24, now);
        }

        // microphone indicator
        if (Voice.micRunning()) {
            boolean hot = Voice.pttActive();
            g.fill(x + 30, y - 14, x + 36, y - 8, hot ? 0xFFFF4444 : 0xFF44CC66);
            if (hot) g.text(f, "listening...", x + 40, y - 15, 0xFFFF8888, true);
        }

        // speech bubble
        int bx = x + (ultra ? 72 : 46);
        if (thinking) {
            String dots = ".".repeat(1 + (int) ((now / 350) % 3));
            g.fill(bx - 1, y - 1, bx + 33, y + 15, 0xFFD97757);
            g.fill(bx, y, bx + 32, y + 14, 0xE0151515);
            g.text(f, dots, bx + 8, y + 3, 0xFFFFFFFF, true);
        } else if (now < bubbleUntil && !bubble.isEmpty()) {
            List<String> lines = wrap(f, bubble, 170, 7);
            int w = 0;
            for (String l : lines) w = Math.max(w, f.width(l));
            int h = lines.size() * 10 + 8;
            int by = y + 16 - h / 2;
            g.fill(bx - 1, by - 1, bx + w + 13, by + h + 1, 0xFFD97757);
            g.fill(bx, by, bx + w + 12, by + h, 0xE0151515);
            g.fill(bx - 5, y + 12, bx - 1, y + 16, 0xFFD97757);
            for (int i = 0; i < lines.size(); i++) g.text(f, lines.get(i), bx + 6, by + 5 + i * 10, 0xFFFFFFFF, true);
        }
    }

    private static List<String> wrap(Font f, String text, int maxW, int maxLines) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split("\\s+")) {
            String trial = cur.length() == 0 ? word : cur + " " + word;
            if (f.width(trial) > maxW && cur.length() > 0) {
                out.add(cur.toString());
                cur = new StringBuilder(word);
            } else cur = new StringBuilder(trial);
        }
        if (cur.length() > 0) out.add(cur.toString());
        if (out.size() > maxLines) {
            out = new ArrayList<>(out.subList(0, maxLines));
            out.set(maxLines - 1, out.get(maxLines - 1) + "...");
        }
        return out;
    }
}
