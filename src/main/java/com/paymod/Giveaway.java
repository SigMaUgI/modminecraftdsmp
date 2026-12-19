package com.paymod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Giveaways. People whisper you  !join  to enter. When the timer ends a wheel spins (3 seconds) and picks a winner,
 * then the normal /pay confirmation window opens for that winner. After you pay, the next winner is drawn.
 */
public final class Giveaway {
    private enum Phase { IDLE, JOINING, SPINNING, WON, AWAIT_PAY, PAUSED, PAID, DONE }

    private static final String NAME = "([A-Za-z0-9_.*]{3,20})";
    private static final Pattern[] JOIN = {
        Pattern.compile("(?i)^[\\s\\p{Cf}]*" + NAME + " whispers(?: to you)?\\s*:?\\s*!join\\b"),
        Pattern.compile("(?i)^[\\s\\p{Cf}]*\\[" + NAME + " (?:->|\u2192) (?:me|you)\\]\\s*:?\\s*!join\\b"),
        Pattern.compile("(?i)^[\\s\\p{Cf}]*(?:\\(?from\\)? )" + NAME + "\\)?\\s*:?\\s*!join\\b"),
        Pattern.compile("(?i)^[\\s\\p{Cf}]*" + NAME + " (?:->|\u2192|\u00bb|>) (?:me|you)\\s*:?\\s*!join\\b"),
    };

    private static final Random RNG = new Random();
    private static Phase phase = Phase.IDLE;
    private static long total, perWinner;
    private static int winnersN, winnersLeft, drawn;
    private static long joinEndAt, joinStart, phaseAt;
    private static boolean fromPayGame;
    private static String host = "";
    private static final Map<String, String> joined = new LinkedHashMap<>();
    private static final ArrayDeque<String> popups = new ArrayDeque<>();
    private static String popName;
    private static long popUntil, popStart;
    private static final List<String> pool = new ArrayList<>();
    private static final List<String> paid = new ArrayList<>();
    private static final List<String> skipped = new ArrayList<>();
    private static String current = "";
    private static List<String> wheel = new ArrayList<>();
    private static int wheelWinner, lastSeg;
    private static boolean confirmOpened;

    private Giveaway() {}

    public static boolean active() { return phase != Phase.IDLE; }
    public static boolean paused() { return phase == Phase.PAUSED; }
    public static int key() { return phase.ordinal() * 1000 + winnersLeft * 10 + (joined.size() > 0 ? 1 : 0); }
    public static String status() {
        return switch (phase) {
            case IDLE -> "No giveaway running.";
            case JOINING -> "Running: " + joined.size() + " joined, starts in " + clock(joinEndAt - System.currentTimeMillis());
            case SPINNING, WON -> "Drawing winner " + drawn + " of " + winnersN + "...";
            case AWAIT_PAY -> "Waiting for you to confirm paying " + current;
            case PAUSED -> "PAUSED: you haven't paid " + current + " yet";
            case PAID -> "Paid " + current + ".";
            case DONE -> "Finished.";
        };
    }

    private static String clock(long ms) {
        long s = Math.max(0, (ms + 999) / 1000);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    private static void sound(net.minecraft.sounds.SoundEvent e, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch));
    }

    /** Some sounds in this version are "Holders" (like the button click). */
    private static void sound(net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> e, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch));
    }

    // ------------------------------------------------------------------ parsing helpers (used by the menu)

    public static int parseSeconds(String in) {
        String s = in == null ? "" : in.trim().toLowerCase().replace(" ", "");
        if (s.isEmpty()) return -1;
        Matcher m = Pattern.compile("(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s?)?").matcher(s);
        if (!m.matches()) return -1;
        try {
            int h = m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
            int mi = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            int se = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
            int t = h * 3600 + mi * 60 + se;
            return t > 0 ? t : -1;
        } catch (NumberFormatException e) { return -1; }
    }

    /** Starts a giveaway from the menu. Returns an error text, or null if it started. */
    public static String startFromMenu(String prize, String winners, String time) {
        if (active()) return "A giveaway is already running.";
        long p = Donations.parseAmount(prize == null ? "" : prize.trim());
        if (p <= 0) return "I can't read the prize. Try something like 50m or 5000000.";
        int w;
        try { w = Integer.parseInt(winners.trim()); } catch (Exception e) { return "Winners must be a number, like 5."; }
        if (w < 1 || w > 50) return "Winners must be between 1 and 50.";
        int sec = parseSeconds(time);
        if (sec < 5) return "I can't read the time. Try 2m, 90s or 1h.";
        if (p / w < 1) return "The prize is too small for that many winners.";
        begin(p, w, sec, false, "you");
        return null;
    }

    // ------------------------------------------------------------------ lifecycle

    public static boolean begin(long totalPrize, int winners, int seconds, boolean pay, String hostName) {
        if (active()) return false;
        total = totalPrize;
        winnersN = winners;
        perWinner = totalPrize / winners;
        joined.clear(); popups.clear(); pool.clear(); paid.clear(); skipped.clear();
        popName = null;
        drawn = 0;
        winnersLeft = 0;
        fromPayGame = pay;
        host = hostName;
        joinStart = System.currentTimeMillis();
        joinEndAt = joinStart + seconds * 1000L;
        phase = Phase.JOINING;
        sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f);
        Dbg.chat("§6[Giveaway] §fStarted: §a$" + Donations.fmt(total) + " §fsplit between §e" + winners + " §fwinners (§a$" + Donations.fmt(perWinner)
            + " §feach). People join by whispering you §b!join§f.");
        return true;
    }

    public static void cancel() {
        if (!active()) return;
        boolean pg = fromPayGame;
        reset();
        Dbg.chat("§6[Giveaway] §fCancelled.");
        if (pg) PayGames.ended(false);
    }

    /** Used by "stop everything": no callbacks. */
    public static void cancelQuiet() { reset(); }

    private static void reset() {
        phase = Phase.IDLE;
        joined.clear(); popups.clear(); pool.clear();
        popName = null;
        fromPayGame = false;
        confirmOpened = false;
    }

    private static void finish(boolean success) {
        boolean pg = fromPayGame;
        reset();
        if (pg) PayGames.ended(success);
    }

    public static void retryPay() {
        if (phase == Phase.PAUSED) { phase = Phase.AWAIT_PAY; confirmOpened = false; }
    }

    public static void skipWinner() {
        if (phase == Phase.PAUSED || phase == Phase.AWAIT_PAY) {
            skipped.add(current);
            afterPay();
        }
    }

    // ------------------------------------------------------------------ joining

    public static void onMessage(String raw) {
        if (phase != Phase.JOINING) return;
        for (Pattern p : JOIN) {
            Matcher m = p.matcher(raw);
            if (m.find()) { join(m.group(1)); return; }
        }
    }

    private static void join(String name) {
        var me = Minecraft.getInstance().player;
        if (me != null && me.getName().getString().equalsIgnoreCase(name)) return;
        String k = name.toLowerCase();
        if (joined.containsKey(k)) return;
        joined.put(k, name);
        popups.add(name);
        Heads.remember(name);
        sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2f);
    }

    // ------------------------------------------------------------------ the draw

    private static void startDraw() {
        pool.clear();
        pool.addAll(joined.values());
        if (pool.isEmpty()) {
            Dbg.chat("§6[Giveaway] §fNobody joined, so there are no winners.");
            Pet.say("Nobody joined the giveaway, bro. Sad.", "sad");
            finish(true);
            return;
        }
        winnersLeft = Math.min(winnersN, pool.size());
        startSpin();
    }

    private static void startSpin() {
        winnersLeft--;
        drawn++;
        current = pool.remove(RNG.nextInt(pool.size()));
        List<String> others = new ArrayList<>(pool);
        Collections.shuffle(others, RNG);
        List<String> w = new ArrayList<>();
        w.add(current);
        for (int i = 0; i < others.size() && w.size() < 12; i++) w.add(others.get(i));
        while (w.size() < 6) w.add(w.get(RNG.nextInt(Math.max(1, w.size()))));   // keep the wheel readable with few people
        Collections.shuffle(w, RNG);
        wheel = w;
        wheelWinner = w.indexOf(current);
        lastSeg = -1;
        phase = Phase.SPINNING;
        phaseAt = System.currentTimeMillis();
        sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.3f);
    }

    private static void afterPay() {
        if (winnersLeft > 0 && !pool.isEmpty()) { phase = Phase.PAID; phaseAt = System.currentTimeMillis(); }
        else { phase = Phase.DONE; phaseAt = System.currentTimeMillis(); sound(SoundEvents.PLAYER_LEVELUP, 1f); }
    }

    public static void tick(Minecraft mc) {
        if (phase == Phase.IDLE) return;
        long now = System.currentTimeMillis();
        switch (phase) {
            case JOINING -> {
                if (popName != null && now >= popUntil) popName = null;
                if (popName == null && !popups.isEmpty()) { popName = popups.poll(); popStart = now; popUntil = now + 2000; }
                if (now >= joinEndAt) startDraw();
            }
            case SPINNING -> {
                double t = Math.min(1.0, (now - phaseAt) / 3000.0);
                int seg = (int) Math.floor(rot(t) / (2 * Math.PI / wheel.size()));
                if (seg != lastSeg) { lastSeg = seg; sound(SoundEvents.UI_BUTTON_CLICK, 1.2f + (float) t * 0.6f); }
                if (now - phaseAt >= 3000) { phase = Phase.WON; phaseAt = now; sound(SoundEvents.PLAYER_LEVELUP, 1f); sound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1f); }
            }
            case WON -> { if (now - phaseAt >= 2400) { phase = Phase.AWAIT_PAY; confirmOpened = false; } }
            case AWAIT_PAY -> {
                if (!confirmOpened && mc.gui.screen() == null) {
                    confirmOpened = true;
                    final String who = current;
                    final long amt = perWinner;
                    mc.gui.setScreen(new ConfirmPayScreen(who, amt, String.valueOf(amt), "pay " + who + " " + amt,
                        "GIVEAWAY " + drawn + "/" + Math.min(winnersN, drawn + winnersLeft),
                        () -> { paid.add(who); afterPay(); },
                        () -> { if (phase == Phase.AWAIT_PAY) phase = Phase.PAUSED; }));
                }
            }
            case PAID -> { if (now - phaseAt >= 1600) startSpin(); }
            case DONE -> { if (now - phaseAt >= 4500) finish(true); }
            default -> {}
        }
    }

    // ------------------------------------------------------------------ drawing

    /** Total wheel rotation (radians) at animation time t in 0..1: spins several times, then lands on the winner at the top. */
    private static double rot(double t) {
        double seg = 2 * Math.PI / wheel.size();
        double center = (wheelWinner + 0.5) * seg;
        double finalRot = -Math.PI / 2 - center + 2 * Math.PI * 6;
        double e = 1 - Math.pow(1 - t, 3);
        return finalRot * e;
    }

    private static String title() {
        return "$" + Donations.fmt(total) + " GIVEAWAY";
    }

    private static String subtitle() {
        return winnersN + (winnersN == 1 ? " WINNER" : " WINNERS") + "  -  $" + Donations.fmt(perWinner) + " EACH";
    }

    public static void render(GuiGraphicsExtractor g) {
        if (phase == Phase.IDLE) return;
        Minecraft mc = Minecraft.getInstance();
        Font f = mc.font;
        long now = System.currentTimeMillis();
        int W = g.guiWidth(), H = g.guiHeight();
        switch (phase) {
            case JOINING -> {
                banner(g, f, W, now);
                if (fromPayGame) PayGames.payerChip(g, W / 2 - 100, 88, host, total);
                popup(g, f, W, now);
            }
            case SPINNING, WON -> wheelScreen(g, f, W, H, now);
            case PAUSED -> {
                int w = 330, x = W / 2 - w / 2;
                g.fill(x - 1, 5, x + w + 1, 45, 0xFFFFAA00);
                g.fill(x, 6, x + w, 44, 0xF0201408);
                Money.centered(g, f, "GIVEAWAY PAUSED", W / 2, 10, 1.3f, 0xFFFFAA00);
                Money.centered(g, f, "You haven't paid " + current + " $" + Donations.fmt(perWinner) + " yet.", W / 2, 25, 1.0f, 0xFFFFFFFF);
                Money.centered(g, f, "Open J > Giveaways > Pay pending winner  (or Skip)", W / 2, 35, 1.0f, 0xFFFFFFFF);
            }
            case AWAIT_PAY, PAID -> {
                int w = 250, x = W / 2 - w / 2;
                g.fill(x, 6, x + w, 24, 0xC0000000);
                Money.centered(g, f, phase == Phase.PAID ? "Paid " + current + "! Next winner in a sec..." : "Confirm paying " + current + " $" + Donations.fmt(perWinner), W / 2, 11, 1.0f, 0xFFFFE066);
            }
            case DONE -> summary(g, f, W, H, now);
            default -> {}
        }
        if (fromPayGame && phase != Phase.JOINING && phase != Phase.DONE) PayGames.payerChip(g, 6, 6, host, total);
    }

    private static void banner(GuiGraphicsExtractor g, Font f, int W, long now) {
        int w = 300, h = 76, x = W / 2 - w / 2, y = 6;
        g.fill(x - 4, y - 4, x + w + 4, y + h + 4, 0x30000000);
        Fx.rainbowBorder(g, x, y, w, h, 2, now);
        g.fillGradient(x, y, x + w, y + h, 0xF03B2766, 0xF01A1038);
        Fx.sheen(g, x, y, w, h, now);
        Fx.sparkles(g, x, y, w, h, 12, now);
        Money.centered(g, f, title(), W / 2, y + 6, 1.7f, 0xFFFFD700);
        Money.centered(g, f, subtitle(), W / 2, y + 26, 1.0f, 0xFFFFFFFF);
        Rainbow.drawCentered(g, f, "WHISPER ME  !join  TO ENTER", W / 2, y + 40, 1.1f);
        long left = joinEndAt - now;
        Money.centered(g, f, "Starts in " + clock(left) + "   |   " + joined.size() + " joined", W / 2, y + 56, 1.0f, 0xFFFFFFFF);
        long total = Math.max(1, joinEndAt - joinStart);
        int bw = w - 12;
        g.fill(x + 6, y + h - 6, x + 6 + bw, y + h - 3, 0xFF222233);
        g.fill(x + 6, y + h - 6, x + 6 + (int) (bw * Math.max(0, Math.min(1.0, left / (double) total))), y + h - 3, 0xFF55FF55);
    }

    /** "+Name" pops up for 2 seconds, then the next one. With nobody joined it just waits. */
    private static void popup(GuiGraphicsExtractor g, Font f, int W, long now) {
        int y = 112;
        if (popName == null) {
            if (joined.isEmpty()) {
                String s = "waiting for someone to join" + ".".repeat(1 + (int) ((now / 400) % 3));
                int w = f.width(s) + 20;
                g.fill(W / 2 - w / 2, y, W / 2 + w / 2, y + 16, 0xA0000000);
                Money.centered(g, f, s, W / 2, y + 4, 1.0f, 0xFFFFFFFF);
            }
            return;
        }
        long age = now - popStart;
        double slide = Math.min(1.0, age / 220.0);
        double fade = age > 1700 ? Math.max(0, 1 - (age - 1700) / 300.0) : 1.0;
        int w = 40 + f.width(popName) * 2 + 20, h = 28;
        int x = W / 2 - w / 2, yy = y - (int) ((1 - slide) * 14);
        int a = (int) (255 * fade);
        if (a < 8) return;
        g.fill(x - 1, yy - 1, x + w + 1, yy + h + 1, (a << 24) | 0x55FF55);
        g.fill(x, yy, x + w, yy + h, ((a * 235 / 255) << 24) | 0x0A1A10);
        Heads.draw(g, popName, x + 6, yy + 4, 20);
        Money.text(g, f, "+" + popName, x + 34, yy + 7, 2f, (a << 24) | 0x55FF55);
    }

    private static void wheelScreen(GuiGraphicsExtractor g, Font f, int W, int H, long now) {
        g.fill(0, 0, W, H, 0x66000000);
        Money.centered(g, f, title(), W / 2, 14, 2.4f, 0xFFFFD700);
        Money.centered(g, f, subtitle(), W / 2, 40, 1.3f, 0xFFFFFFFF);
        Money.centered(g, f, "Drawing winner " + drawn + " of " + Math.min(winnersN, drawn + winnersLeft), W / 2, 58, 1.0f, 0xFFFFFFFF);

        int cx = W / 2, cy = H / 2 + 22, R = Math.max(50, Math.min(92, (H - 120) / 2));
        double age = now - phaseAt;
        double t = phase == Phase.SPINNING ? Math.min(1.0, age / 3000.0) : 1.0;
        double r0 = rot(t);
        int n = wheel.size();
        double seg = 2 * Math.PI / n;

        // glow + rim
        for (int i = 0; i < 72; i++) {
            double a = i * Math.PI / 36;
            int px = (int) (cx + Math.cos(a) * (R + 7)), py = (int) (cy + Math.sin(a) * (R + 7));
            g.fill(px - 2, py - 2, px + 2, py + 2, ((now / 120 + i) % 2 == 0) ? 0xFFFFD700 : 0xFFFFFFFF);
        }
        // coloured slices drawn as 360 thin spokes
        for (int d = 0; d < 360; d++) {
            double wa = d * Math.PI / 180;
            int k = Math.min(n - 1, (int) (wa / seg));
            float hue = (k * 0.618f) % 1f;
            int rgb = Mth.hsvToRgb(hue, 0.62f, (k % 2 == 0) ? 0.98f : 0.80f);
            boolean edge = (wa % seg) < Math.PI / 180 * 1.2;
            g.pose().pushMatrix();
            g.pose().translate(cx, cy);
            g.pose().rotate((float) (r0 + wa));
            g.fill(0, -1, R, 2, edge ? 0xFF1A1A2A : (0xFF000000 | rgb));
            g.pose().popMatrix();
        }
        // names
        for (int k = 0; k < n; k++) {
            String nm = wheel.get(k);
            if (nm.length() > 9) nm = nm.substring(0, 9);
            g.pose().pushMatrix();
            g.pose().translate(cx, cy);
            g.pose().rotate((float) (r0 + (k + 0.5) * seg));
            g.text(f, nm, (int) (R * 0.30), -4, 0xFFFFFFFF, true);
            g.pose().popMatrix();
        }
        // hub + pointer
        g.fill(cx - 8, cy - 8, cx + 8, cy + 8, 0xFF1A1A2A);
        g.fill(cx - 5, cy - 5, cx + 5, cy + 5, 0xFFFFD700);
        for (int i = 0; i < 14; i++) g.fill(cx - 8 + i / 2, cy - R - 12 + i, cx + 9 - i / 2, cy - R - 11 + i, 0xFFFF4455);

        if (phase == Phase.WON) {
            long wa = now - phaseAt;
            Fx.confetti(g, 0, 0, W, H, wa, 90);
            int bw = 280, bh = 56, bx = W / 2 - bw / 2, by = H - bh - 14;
            Fx.rainbowBorder(g, bx, by, bw, bh, 2, now);
            g.fillGradient(bx, by, bx + bw, by + bh, 0xF03B2766, 0xF01A1038);
            Heads.draw(g, current, bx + 10, by + 10, 36);
            Money.text(g, f, "WINNER", bx + 56, by + 8, 1.2f, 0xFFFFD700);
            Money.text(g, f, current, bx + 56, by + 22, 2f, 0xFFFFFFFF);
            Money.text(g, f, "wins $" + Donations.fmt(perWinner), bx + 56, by + 42, 1.0f, Money.GREEN);
        }
    }

    private static void summary(GuiGraphicsExtractor g, Font f, int W, int H, long now) {
        int w = 300, h = 40 + Math.min(6, paid.size()) * 11 + 14, x = W / 2 - w / 2, y = 10;
        Fx.rainbowBorder(g, x, y, w, h, 2, now);
        g.fillGradient(x, y, x + w, y + h, 0xF03B2766, 0xF01A1038);
        Money.centered(g, f, "GIVEAWAY COMPLETE", W / 2, y + 6, 1.5f, 0xFFFFD700);
        Money.centered(g, f, paid.size() + " paid  |  $" + Donations.fmt(perWinner) + " each", W / 2, y + 24, 1.0f, 0xFFFFFFFF);
        for (int i = 0; i < paid.size() && i < 6; i++) Money.centered(g, f, (i + 1) + ". " + paid.get(i), W / 2, y + 38 + i * 11, 1.0f, 0xFFFFFFFF);
        Fx.confetti(g, 0, 0, W, H, now - phaseAt, 60);
    }

    /** Icon for the pay-game list at the top-left. */
    public static void drawIcon(GuiGraphicsExtractor g, int x, int y) {
        Font f = Minecraft.getInstance().font;
        long now = System.currentTimeMillis();
        g.fill(x - 2, y - 2, x + 156 + 2, y + 44 + 2, 0xFFFF6BB5);
        g.fillGradient(x, y, x + 156, y + 44, 0xE0201838, 0xE00A0614);
        g.fill(x, y, x + 156, y + 1, 0x40FFFFFF);
        int bob = (int) (Math.sin(now / 300.0) * 2);
        int bx = x + 12, by = y + 17 + bob;
        g.fill(bx, by + 8, bx + 26, by + 24, 0xFFE04A5A);        // box
        g.fill(bx - 2, by + 3, bx + 28, by + 10, 0xFFFF6B7A);    // lid
        g.fill(bx + 11, by + 3, bx + 15, by + 24, 0xFFFFD700);   // ribbon
        g.fill(bx - 2, by + 5, bx + 28, by + 7, 0xFFFFD700);
        g.fill(bx + 4, by - 2, bx + 12, by + 3, 0xFFFFD700);     // bow
        g.fill(bx + 14, by - 2, bx + 22, by + 3, 0xFFFFD700);
        g.fill(bx + 11, by, bx + 15, by + 3, 0xFFFFB300);
        Fx.sparkles(g, x + 4, y + 4, 40, 38, 5, now);
        Money.text(g, f, "$50M", x + 50, y + 5, 1.3f, Money.GREEN);
        g.text(f, "= GIVEAWAY", x + 50, y + 19, 0xFFFFFFFF, true);
        g.text(f, "5 win $10M each", x + 50, y + 31, 0xFFFF9BD2, true);
    }
}
