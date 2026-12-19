package com.paymod;

import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Runs the pay games one at a time. A payment that arrives during a game waits in line. */
public final class PayGames {
    private record Req(String type, String user, long amount) {}

    private static final ArrayDeque<Req> queue = new ArrayDeque<>();
    private static long nextAt;

    private PayGames() {}

    public static boolean busy() { return JumpGame.active || BuildGame.active || Giveaway.active(); }

    public static void offer(String type, String user, long amount, boolean force) {
        if (!force && !Config.d.payIcon) return;
        Req r = new Req(type, user, amount);
        if (busy() || nextAt != 0) queue.add(r);
        else start(r);
    }

    private static void start(Req r) {
        boolean ok = switch (r.type) {
            case "jump" -> JumpGame.begin(r.user, r.amount);
            case "giveaway" -> Giveaway.begin(50_000_000L, 5, 120, true, r.user);
            default -> BuildGame.begin(r.user, r.amount);
        };
        if (!ok) queue.clear();
    }

    /** Called by a game when it ends. success=false (stopped / error) also clears the line. */
    public static void ended(boolean success) {
        if (!success) { queue.clear(); nextAt = 0; return; }
        Pet.celebrate();
        if (!queue.isEmpty()) nextAt = System.currentTimeMillis() + 3500;
    }

    public static void tick() {
        if (nextAt != 0 && System.currentTimeMillis() >= nextAt && !busy()) {
            nextAt = 0;
            Req r = queue.poll();
            if (r != null) start(r);
        }
    }

    public static void stopAll() {
        queue.clear();
        nextAt = 0;
        JumpGame.abort();
        BuildGame.abort();
        Giveaway.cancelQuiet();
    }

    public static void render(GuiGraphicsExtractor g) {
        if (!Config.d.payIcon) return;
        if (!busy() && nextAt == 0) {
            JumpGame.drawIcon(g, 6, 6);
            Giveaway.drawIcon(g, 6, 56);
            BuildGame.drawIcon(g, 6, 106);
            return;
        }
        if (queue.isEmpty()) return;
        Font f = Minecraft.getInstance().font;
        int h = 16 + queue.size() * 11;
        g.fill(4, 4, 150, 4 + h, 0xB0000000);
        g.text(f, "UP NEXT", 8, 8, 0xFFFFD700, true);
        int i = 0;
        for (Req r : queue) {
            g.text(f, (i + 1) + ". " + (r.type.equals("jump") ? "Jumping jacks" : r.type.equals("giveaway") ? "Giveaway" : "Fill a massive area") + " - " + r.user, 8, 19 + i * 11, 0xFFFFFFFF, true);
            if (++i >= 6) break;
        }
    }
}
