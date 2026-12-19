package com.paymod;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Claudity: a glowing little spirit. In the world he floats next to you (see PetBody).
 * On the screen he shows up at the left while he talks, thinks or listens, with a speech bubble.
 */
public final class Pet {
    public static volatile String mood = "neutral";
    private static volatile String bubble = "";
    private static volatile long bubbleStart, bubbleUntil;
    private static volatile boolean thinking;
    private static volatile long lastActive = System.currentTimeMillis();
    private static volatile long hopStart, transformUntil, bannerUntil, heardUntil;
    private static volatile String heard = "";

    private static final Random RNG = new Random();

    private Pet() {}

    private static String pick(String[] a) { return a[RNG.nextInt(a.length)]; }

    // lines that actually make sense: he reacts to what happened
    private static final String[] T1 = {
        "Yooo {u} just paid you ${a}! What's good {u}, appreciate you gang.",
        "Ayy {u} threw ${a} your way. Respect, bro.",
        "{u} sent ${a}. That's a W, gang.",
        "What's good {u}! Thanks for the ${a}, we're eating today."};
    private static final String[] T2 = {
        "Nah, {u} paid you ${a}?! That's crazy, bro.",
        "Yo gang, {u} is cooking. ${a} just landed.",
        "{u} really sent ${a}. Say thank you, bro, say it."};
    private static final String[] T3 = {
        "BRO. {u} just paid ${a}! That's actually insane, what's good?!",
        "Nahhh ${a} from {u}?! I'm not even gonna act normal about this one."};
    private static final String[] T4 = {
        "NAHHH! {u} PAID ${a}?! GANG I'M TRANSFORMING, STAND BACK!",
        "WHAT'S GOOOOD {u}! ${a}! This is the biggest one ever, bro!"};
    private static final String[] DONE = {
        "Yo that's done, nice work gang. You earned it.",
        "Clean. That was easy, bro. What's good, who's next?",
        "And that's how it's done. Respect, gang."};
    private static final String[] HEY = {
        "What's good, bro? I'm listening.", "Yo, what's up gang? Go ahead.", "I'm here, what do you need?"};

    /** Reaction to a payment: bigger payment, bigger show. */
    public static void react(String user, long amount) {
        if (!Config.d.claudityOn || !Config.d.petVisible || !Config.d.petReacts) return;
        long now = System.currentTimeMillis();
        String line, m;
        if (amount >= 1_000_000_000L) {
            line = pick(T4); m = "surprised";
            transformUntil = now + 18_000;
            bannerUntil = now + 5_000;
        } else if (amount >= 100_000_000L) { line = pick(T3); m = "laughing"; }
        else if (amount >= 10_000_000L) { line = pick(T2); m = "laughing"; }
        else if (amount >= 1_000_000L) { line = pick(T1); m = "happy"; }
        else return;
        hopStart = now;
        line = line.replace("{u}", user).replace("{a}", Donations.fmt(amount));
        say(line, m);
        Voice.speak(line, m);
    }

    /** A pay game was finished. */
    public static void celebrate() {
        if (!Config.d.claudityOn || !Config.d.petVisible || !Config.d.petReacts) return;
        hopStart = System.currentTimeMillis();
        String line = pick(DONE);
        say(line, "laughing");
        Voice.speak(line, "laughing");
    }

    /** The player said "hey claude" with nothing after it. */
    public static void wake() {
        String line = pick(HEY);
        say(line, "happy");
        Voice.speak(line, "happy");
    }

    public static void say(String text, String m) {
        long now = System.currentTimeMillis();
        bubble = text;
        bubbleStart = now;
        mood = m == null ? "neutral" : m;
        bubbleUntil = now + Math.max(6500, text.length() * 75L);
        thinking = false;
        lastActive = now;
    }

    public static void think(boolean t) {
        thinking = t;
        if (t) lastActive = System.currentTimeMillis();
    }

    /** Shows what the microphone just heard, so you can tell it is working. */
    public static void heard(String text) {
        heard = text;
        heardUntil = System.currentTimeMillis() + 5000;
    }

    public static boolean transformed() { return System.currentTimeMillis() < transformUntil; }
    public static double hop() {
        long s = System.currentTimeMillis() - hopStart;
        return s < 600 ? Math.sin(Math.PI * s / 600.0) : 0;
    }

    // ------------------------------------------------------------------ drawing helpers

    private static void disc(GuiGraphicsExtractor g, float cx, float cy, float r, int col) { ell(g, cx, cy, r, r, col); }

    /** Filled ellipse made from horizontal slices (smooth enough at this size). */
    private static void ell(GuiGraphicsExtractor g, float cx, float cy, float rx, float ry, int col) {
        if (ry < 0.6f) { g.fill(Math.round(cx - rx), Math.round(cy), Math.round(cx + rx), Math.round(cy) + 1, col); return; }
        int y0 = (int) Math.floor(cy - ry), y1 = (int) Math.ceil(cy + ry);
        for (int y = y0; y < y1; y++) {
            float dy = (y + 0.5f - cy) / ry;
            if (Math.abs(dy) >= 1) continue;
            float half = (float) (rx * Math.sqrt(1 - dy * dy));
            g.fill(Math.round(cx - half), y, Math.round(cx + half), y + 1, col);
        }
    }

    private static int a(int alpha, int rgb) { return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF); }

    private static final int INK = 0xFF14202C;

    private static void eyes(GuiGraphicsExtractor g, float cx, float cy, String m, long now, int mx, int my) {
        boolean blink = (now % 4200) < 140 || ((now / 4200) % 3 == 0 && (now % 4200) > 300 && (now % 4200) < 420);
        for (int side = -1; side <= 1; side += 2) {
            float ex = cx + side * 7.5f, ey = cy - 1;
            switch (m) {
                case "happy", "laughing" -> { // happy arcs  ^ ^
                    for (int i = -3; i <= 3; i++) g.fill(Math.round(ex + i), Math.round(ey - (3 - Math.abs(i)) * 0.8f), Math.round(ex + i) + 1, Math.round(ey - (3 - Math.abs(i)) * 0.8f) + 2, INK);
                }
                case "sad" -> {
                    ell(g, ex, ey + 1, 2.6f, 3.6f, INK);
                    g.fill((int) ex - 1, (int) ey - 1, (int) ex + 1, (int) ey, 0xFFFFFFFF);
                    g.fill((int) ex, (int) (ey + 5 + (now / 90) % 9), (int) ex + 2, (int) (ey + 8 + (now / 90) % 9), 0xFF7FD6FF);
                    g.fill((int) (ex - 3 + (side > 0 ? 1 : 0)), (int) ey - 7 + (side > 0 ? 0 : 1), (int) (ex + 3 + (side > 0 ? 0 : -1)), (int) ey - 6 + (side > 0 ? 0 : 1), INK);
                }
                case "angry" -> {
                    ell(g, ex, ey + 1, 2.8f, 3f, INK);
                    for (int i = -3; i <= 3; i++) g.fill((int) (ex + i), (int) (ey - 6 + (side * i) / 2), (int) (ex + i) + 1, (int) (ey - 4 + (side * i) / 2), INK);
                }
                case "surprised" -> {
                    disc(g, ex, ey, 4.6f, 0xFFFFFFFF);
                    disc(g, ex, ey, 2.4f, INK);
                }
                case "smug" -> {
                    ell(g, ex, ey + 1, 3f, 3.4f, INK);
                    g.fill((int) ex - 4, (int) ey - 3, (int) ex + 4, (int) ey + 1, 0xFF6FBFE6);
                    g.fill((int) ex - 4, (int) ey + 1, (int) ex + 4, (int) ey + 2, INK);
                }
                case "sleepy" -> g.fill((int) ex - 3, (int) ey + 2, (int) ex + 3, (int) ey + 3, INK);
                default -> {
                    if (blink) { g.fill((int) ex - 3, (int) ey + 1, (int) ex + 3, (int) ey + 2, INK); }
                    else {
                        float lx = 0, ly = 0;
                        if (m.equals("thinking")) { lx = 1.4f; ly = -1.8f; }
                        else {
                            lx = (float) Math.max(-1.4, Math.min(1.4, (mx - cx) / 120.0));
                            ly = (float) Math.max(-1.2, Math.min(1.2, (my - cy) / 120.0));
                        }
                        ell(g, ex, ey, 3.1f, 4.1f, INK);
                        g.fill(Math.round(ex - 1.5f + lx), Math.round(ey - 2.6f + ly), Math.round(ex + 0.5f + lx), Math.round(ey - 0.8f + ly), 0xFFFFFFFF);
                        g.fill(Math.round(ex + 0.6f + lx), Math.round(ey + 1.2f + ly), Math.round(ex + 1.6f + lx), Math.round(ey + 2.2f + ly), 0xAAFFFFFF);
                    }
                }
            }
        }
    }

    private static void mouth(GuiGraphicsExtractor g, float cx, float cy, String m, long now) {
        float my = cy + 7;
        if (Voice.isSpeaking()) {                       // lip sync
            float open = 1.5f + (float) (Math.abs(Math.sin(now / 85.0)) * 3.2 + Math.abs(Math.sin(now / 53.0)) * 1.6);
            ell(g, cx, my + 1, 3.4f, open, INK);
            if (open > 3) ell(g, cx, my + 1 + open * 0.45f, 2.2f, open * 0.45f, 0xFFE8707A);
            return;
        }
        switch (m) {
            case "happy" -> { for (int i = -4; i <= 4; i++) g.fill((int) (cx + i), (int) (my + 3 - (4 - Math.abs(i)) * 0.7f), (int) (cx + i) + 1, (int) (my + 3 - (4 - Math.abs(i)) * 0.7f) + 2, INK); }
            case "laughing" -> {
                float open = 3.5f + (float) (Math.abs(Math.sin(now / 80.0)) * 3);
                ell(g, cx, my + 1, 5f, open, INK);
                ell(g, cx, my + 1 + open * 0.5f, 3.4f, open * 0.5f, 0xFFE8707A);
            }
            case "sad" -> { for (int i = -4; i <= 4; i++) g.fill((int) (cx + i), (int) (my + 1 + (4 - Math.abs(i)) * 0.6f), (int) (cx + i) + 1, (int) (my + 1 + (4 - Math.abs(i)) * 0.6f) + 2, INK); }
            case "angry" -> g.fill((int) cx - 4, (int) my + 2, (int) cx + 4, (int) my + 4, INK);
            case "surprised" -> { ell(g, cx, my + 2, 2.8f, 3.6f, INK); ell(g, cx, my + 3, 1.7f, 2f, 0xFFE8707A); }
            case "smug" -> { g.fill((int) cx - 4, (int) my + 2, (int) cx + 3, (int) my + 3, INK); g.fill((int) cx + 3, (int) my + 1, (int) cx + 6, (int) my + 2, INK); g.fill((int) cx + 5, (int) my, (int) cx + 7, (int) my + 1, INK); }
            case "thinking" -> g.fill((int) cx - 2, (int) my + 2, (int) cx + 3, (int) my + 3, INK);
            case "sleepy" -> ell(g, cx, my + 2, 1.8f, 1.4f, INK);
            default -> { for (int i = -3; i <= 3; i++) g.fill((int) (cx + i), (int) (my + 2 - (3 - Math.abs(i)) * 0.5f), (int) (cx + i) + 1, (int) (my + 2 - (3 - Math.abs(i)) * 0.5f) + 1, INK); g.fill((int) cx - 3, (int) my + 2, (int) cx + 4, (int) my + 3, INK); }
        }
    }

    /** The full character at (cx, cy), radius ~20. */
    private static void body(GuiGraphicsExtractor g, float cx, float cy, float scale, String m, long now, int mx, int my, boolean ultra) {
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(scale, scale);
        g.pose().translate(-cx, -cy);

        int main = ultra ? 0xFFFFC53D : 0xFF62D2FF, deep = ultra ? 0xFFD9902A : 0xFF2F9AE0, light = ultra ? 0xFFFFF0A8 : 0xFFB5EEFF;
        float flap = (float) Math.sin(now / 90.0);
        // glow
        int gl = 22 + (int) (Math.sin(now / 400.0) * 8);
        disc(g, cx, cy, 31, a(gl / 2, main));
        disc(g, cx, cy, 26, a(gl, main));
        // wings
        for (int side = -1; side <= 1; side += 2) {
            ell(g, cx + side * 21, cy - 8 - flap * 3, 7, 12 + flap * 2, a(130, light));
            ell(g, cx + side * 21, cy - 8 - flap * 3, 4.5f, 9 + flap * 2, a(120, 0xFFFFFF));
        }
        // body: dark rim, main, lighter belly, shine
        disc(g, cx, cy, 20.5f, deep);
        disc(g, cx, cy - 0.5f, 19, main);
        ell(g, cx, cy + 8, 13, 9, a(120, light));
        ell(g, cx - 7, cy - 11, 6, 3.4f, a(190, 0xFFFFFF));
        // ear-ish tufts + halo
        ell(g, cx - 13, cy - 16, 3.4f, 5.5f, main);
        ell(g, cx + 13, cy - 16, 3.4f, 5.5f, main);
        float hy = cy - 27 + (float) Math.sin(now / 300.0) * 1.5f;
        g.fill(Math.round(cx - 8), Math.round(hy), Math.round(cx + 8), Math.round(hy) + 2, ultra ? 0xFFFFE066 : 0xFFFFFFFF);
        // cheeks
        if (m.equals("happy") || m.equals("laughing") || m.equals("smug")) {
            ell(g, cx - 13, cy + 5, 3.2f, 2f, 0x99FF8FA3);
            ell(g, cx + 13, cy + 5, 3.2f, 2f, 0x99FF8FA3);
        }
        if (ultra) {   // crown
            g.fill((int) cx - 11, (int) cy - 33, (int) cx + 11, (int) cy - 29, 0xFFFFD700);
            for (int k = -1; k <= 1; k++) g.fill((int) cx + k * 8 - 2, (int) cy - 38, (int) cx + k * 8 + 2, (int) cy - 33, 0xFFFFD700);
        }
        eyes(g, cx, cy, m, now, mx, my);
        mouth(g, cx, cy, m, now);
        if (m.equals("angry")) { g.fill((int) cx - 16, (int) cy + 3, (int) cx - 12, (int) cy + 5, 0xFFE0483A); g.fill((int) cx + 12, (int) cy + 3, (int) cx + 16, (int) cy + 5, 0xFFE0483A); }
        g.pose().popMatrix();
    }

    // ------------------------------------------------------------------ HUD

    public static void render(GuiGraphicsExtractor g) {
        if (!Config.d.claudityOn || !Config.d.petVisible) return;
        Minecraft mc = Minecraft.getInstance();
        Font f = mc.font;
        long now = System.currentTimeMillis();
        int W = g.guiWidth(), H = g.guiHeight();
        boolean ultra = transformed();
        boolean talking = now < bubbleUntil && !bubble.isEmpty();
        boolean active = talking || thinking || now < heardUntil || Voice.listening() || Voice.isSpeaking() || ultra || now < bannerUntil;
        boolean bodyInWorld = PetBody.working();
        // with a working in-world follower the screen version only appears while he is doing something
        if (bodyInWorld && !active) return;

        String m = thinking ? "thinking" : (talking ? mood : (now - lastActive > 90_000 ? "sleepy" : "neutral"));
        float cx = 46, cy = H / 2f + (float) Math.sin(now / 520.0) * 3 - (float) (hop() * 18);
        float scale = ultra ? 1.35f : 1f;

        if (ultra) {
            for (int k = 0; k < 14; k++) {
                double ang = k * Math.PI / 7 + now / 500.0, len = 42 + Math.sin(now / 120.0 + k) * 6;
                int px = (int) (cx + Math.cos(ang) * len), py = (int) (cy + Math.sin(ang) * len);
                g.fill(px - 2, py - 2, px + 2, py + 2, k % 2 == 0 ? 0xFFFFD700 : 0xFFFFFFFF);
            }
            Fx.sparkles(g, (int) cx - 50, (int) cy - 50, 100, 100, 22, now);
        }
        // ground shadow
        ell(g, cx, cy + 34, 17, 3, 0x33000000);
        float ox = (float) Math.sin(now / 77.0) * (ultra ? 1.5f : 0);
        body(g, cx + ox, cy, scale, m, now, (int) (cx + Math.sin(now / 1700.0) * 140), (int) (cy + Math.cos(now / 2300.0) * 60), ultra);
        if (m.equals("sleepy")) g.text(f, "z", (int) cx + 26, (int) cy - 24 - (int) ((now / 200) % 6), 0xFFAAAAFF, true);

        if (now < bannerUntil) {
            Money.centered(g, f, "ULTRA CLAUDITY", W / 2, 50, 2.6f, 0xFFFFD700);
            Fx.sparkles(g, W / 2 - 130, 40, 260, 40, 24, now);
        }

        // status chip above him
        String chip = thinking ? "thinking" : Voice.isSpeaking() ? "talking" : Voice.listening() ? "listening" : null;
        if (chip != null) {
            int cw = f.width(chip) + 14;
            int chx = (int) cx - cw / 2, chy = (int) cy - 52;
            g.fill(chx - 1, chy - 1, chx + cw + 1, chy + 12, a(255, thinking ? 0xFFB020 : Voice.isSpeaking() ? 0x62D2FF : 0x55FF77));
            g.fill(chx, chy, chx + cw, chy + 11, 0xF0101820);
            g.fill(chx + 4, chy + 4, chx + 7, chy + 7, (now / 300) % 2 == 0 ? 0xFFFFFFFF : 0xFF666666);
            g.text(f, chip, chx + 10, chy + 2, 0xFFFFFFFF, true);
        }

        if (now < heardUntil) {
            String hs = "heard: " + heard;
            if (hs.length() > 60) hs = hs.substring(0, 60) + "...";
            int hw = f.width(hs) + 12, hx = (int) cx - 30, hy = (int) cy + 44;
            g.fill(hx - 1, hy - 1, hx + hw + 1, hy + 13, 0xFF55FF77);
            g.fill(hx, hy, hx + hw, hy + 12, 0xF0101820);
            g.text(f, hs, hx + 6, hy + 2, 0xFFCFFFD8, true);
        }

        // speech bubble with typewriter text
        int bx = (int) cx + 42;
        if (thinking) {
            String dots = ".".repeat(1 + (int) ((now / 350) % 3));
            g.fill(bx - 1, (int) cy - 9, bx + 35, (int) cy + 9, 0xFF62D2FF);
            g.fill(bx, (int) cy - 8, bx + 34, (int) cy + 8, 0xF0101820);
            g.text(f, dots, bx + 11, (int) cy - 4, 0xFFFFFFFF, true);
        } else if (talking) {
            int shown = (int) Math.min(bubble.length(), (now - bubbleStart) / 24);
            List<String> full = wrap(f, bubble, 190, 9);
            int w = 0;
            for (String l : full) w = Math.max(w, f.width(l));
            int h = full.size() * 11 + 10;
            int by = (int) cy - h / 2;
            g.fill(bx - 2, by - 2, bx + w + 16, by + h + 2, 0x44000000);
            g.fill(bx - 1, by - 1, bx + w + 15, by + h + 1, Rainbow.color(now / 2500.0));
            g.fillGradient(bx, by, bx + w + 14, by + h, 0xF01A2432, 0xF00C121C);
            g.fill(bx - 5, (int) cy - 2, bx, (int) cy + 3, Rainbow.color(now / 2500.0));
            int left = shown;
            for (int i = 0; i < full.size() && left > 0; i++) {
                String l = full.get(i);
                String part = l.substring(0, Math.min(l.length(), left));
                left -= l.length() + 1;
                g.text(f, part, bx + 7, by + 6 + i * 11, 0xFFFFFFFF, true);
            }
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
