package com.paymod;

import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Runs the pay games one at a time. A payment that arrives during a game waits in line and starts by itself. */
public final class PayGames {
    private record Req(String type, String user, long amount) {}

    private static final ArrayDeque<Req> queue = new ArrayDeque<>();
    private static long nextAt;          // earliest time the next queued game may start
    private static String nowType = "", nowUser = "";

    private PayGames() {}

    public static boolean busy() { return JumpGame.active || BuildGame.active || Giveaway.active(); }

    public static void offer(String type, String user, long amount, boolean force) {
        if (!force && !Config.d.payIcon) return;
        queue.add(new Req(type, user, amount));
        if (!busy() && nextAt == 0) nextAt = System.currentTimeMillis();   // nothing running: go now
    }

    private static boolean start(Req r) {
        nowType = r.type;
        nowUser = r.user;
        return switch (r.type) {
            case "jump" -> JumpGame.begin(r.user, r.amount);
            case "giveaway" -> Giveaway.begin(50_000_000L, 5, 120, true, r.user);
            default -> BuildGame.begin(r.user, r.amount);
        };
    }

    /** Called by a game when it ends. The next one in line starts a few seconds later. */
    public static void ended(boolean success) {
        if (success) Pet.celebrate();
        nextAt = System.currentTimeMillis() + (success ? 3500 : 2000);
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) { queue.clear(); nextAt = 0; return; }
        if (busy() || queue.isEmpty()) return;
        if (nextAt == 0) nextAt = System.currentTimeMillis();
        if (System.currentTimeMillis() < nextAt) return;
        nextAt = 0;
        Req r = queue.poll();
        if (r != null && !start(r)) nextAt = System.currentTimeMillis() + 500;   // couldn't start that one: skip it, try the next
    }

    public static void stopAll() {
        queue.clear();
        nextAt = 0;
        JumpGame.abort();
        BuildGame.abort();
        Giveaway.cancelQuiet();
    }

    private static String nice(String type) {
        return type.equals("jump") ? "Jumping jacks" : type.equals("giveaway") ? "Giveaway" : "Fill a massive area";
    }

    /** Small "who paid for this" tag shown on every minigame. */
    public static void payerChip(GuiGraphicsExtractor g, int x, int y, String user, long amount) {
        Font f = Minecraft.getInstance().font;
        long now = System.currentTimeMillis();
        String name = user == null || user.isEmpty() ? "?" : user;
        int w = 26 + (int) (f.width("paid by " + name) * 1.0f) + 10 + Money.width(f, amount, 1f);
        int h = 20;
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, Rainbow.color(now / 2000.0));
        g.fillGradient(x, y, x + w, y + h, 0xF03B2766, 0xF01A1038);
        Heads.draw(g, name, x + 3, y + 2, 16);
        g.text(f, "paid by ", x + 24, y + 6, 0xFFFFE066, true);
        g.text(f, name, x + 24 + f.width("paid by "), y + 6, 0xFFFFFFFF, true);
        Money.draw(g, f, amount, x + 24 + f.width("paid by " + name) + 8, y + 6, 1f, 0xFFFFFFFF);
    }

    public static void render(GuiGraphicsExtractor g) {
        if (!Config.d.payIcon) return;
        boolean waiting = !queue.isEmpty();
        if (!busy() && !waiting) {
            JumpGame.drawIcon(g, 6, 6);
            Giveaway.drawIcon(g, 6, 56);
            BuildGame.drawIcon(g, 6, 106);
            TpActions.drawIcon(g, 6, 156, false);
            TpActions.drawIcon(g, 6, 206, true);
            return;
        }
        if (!waiting) return;
        Font f = Minecraft.getInstance().font;
        int shown = Math.min(6, queue.size());
        int w = 150;
        int i = 0;
        for (Req r : queue) { w = Math.max(w, f.width((i + 1) + ". " + nice(r.type) + " - " + r.user) + 16); if (++i >= 6) break; }
        int h = 30 + shown * 11 + (queue.size() > 6 ? 11 : 0);
        g.fill(4, 4, 4 + w, 4 + h, 0xD0000000);
        g.text(f, "UP NEXT  (" + queue.size() + ")", 8, 8, 0xFFFFD700, true);
        if (busy()) {
            String cur = JumpGame.active ? "Jumping jacks" : BuildGame.active ? "Fill a massive area" : "Giveaway";
            g.text(f, "now: " + cur + (nowUser.isEmpty() ? "" : " - " + nowUser), 8, 19, 0xFFFFFFFF, true);
        }
        else g.text(f, "starting soon...", 8, 19, 0xFF55FF55, true);
        i = 0;
        for (Req r : queue) {
            g.text(f, (i + 1) + ". " + nice(r.type) + " - " + r.user, 8, 30 + i * 11, 0xFFFFFFFF, true);
            if (++i >= 6) break;
        }
        if (queue.size() > 6) g.text(f, "+" + (queue.size() - 6) + " more", 8, 30 + 6 * 11, 0xFFFFFFFF, true);
    }
}
