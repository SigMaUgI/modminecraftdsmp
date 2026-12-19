package com.paymod;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** Pay games: $25M = 20 jumping jacks. Locked front-facing third person, 1s cooldown between jumps. */
public final class JumpGame {
    public static boolean active = false;

    private static final int GOAL = 20;
    private static final long COOLDOWN = 1000;
    private static int jumps;
    private static long cooldownUntil, lastJump, startAt, doneAt;
    private static boolean wasGround;
    private static float lockYaw;
    private static final float LOCK_PITCH = 12f;
    private static CameraType prevCamera;
    private static float openAmt;
    private static String donor = "";
    private static long amount;

    private JumpGame() {}

    public static boolean begin(String user, long amt) {
        Minecraft mc = Minecraft.getInstance();
        if (active || mc.player == null) return false;
        active = true;
        jumps = 0;
        openAmt = 0;
        cooldownUntil = 0;
        lastJump = 0;
        doneAt = 0;
        startAt = System.currentTimeMillis();
        donor = user;
        amount = amt;
        prevCamera = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        lockYaw = mc.player.getYRot();
        wasGround = mc.player.onGround();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f));
        return true;
    }

    public static void abort() { if (active) finish(false); }

    /** 0 = arms down / feet together, 1 = arms up / feet apart. Used by the player-model mixin. */
    public static float open() { return openAmt; }

    /** Keeps the camera in front-facing third person; F5 does nothing while the game is on. */
    public static void lockCamera(Minecraft mc) {
        if (!active) return;
        var o = mc.options;
        while (o.keyTogglePerspective.consumeClick()) { /* eaten: no perspective change */ }
        if (o.getCameraType() != CameraType.THIRD_PERSON_FRONT) o.setCameraType(CameraType.THIRD_PERSON_FRONT);
    }

    private static void finish(boolean success) {
        Minecraft mc = Minecraft.getInstance();
        active = false;
        if (prevCamera != null) mc.options.setCameraType(prevCamera);
        if (success) {
            doneAt = System.currentTimeMillis();
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1f));
        }
        PayGames.ended(success);
    }

    /** Called at the START of every client tick. */
    public static void tick(Minecraft mc) {
        if (!active) return;
        var p = mc.player;
        if (p == null) { finish(false); return; }
        lockCamera(mc);
        p.setYRot(lockYaw);
        p.setXRot(LOCK_PITCH);
        p.yRotO = lockYaw;
        p.xRotO = LOCK_PITCH;
        var o = mc.options;
        o.keyUp.setDown(false);
        o.keyDown.setDown(false);
        o.keyLeft.setDown(false);
        o.keyRight.setDown(false);
        o.keySprint.setDown(false);
        long now = System.currentTimeMillis();
        if (now < cooldownUntil) o.keyJump.setDown(false);
        boolean ground = p.onGround();
        if (wasGround && !ground && p.getDeltaMovement().y > 0) {
            jumps++;
            lastJump = now;
            cooldownUntil = now + COOLDOWN;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f + jumps * 0.03f));
            if (jumps >= GOAL) finish(true);
        }
        wasGround = ground;
        openAmt += ((ground ? 0f : 1f) - openAmt) * 0.6f;
    }

    // ------------------------------------------------------------------ drawing

    private static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int border) {
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, border);
        g.fillGradient(x, y, x + w, y + h, 0xE0201838, 0xE00A0614);
        g.fill(x, y, x + w, y + 1, 0x40FFFFFF);
    }

    public static void drawIcon(GuiGraphicsExtractor g, int x, int y) {
        Font f = Minecraft.getInstance().font;
        long now = System.currentTimeMillis();
        panel(g, x, y, 128, 44, 0xFFFFD700);
        float open = (float) ((Math.sin(now / 260.0) + 1) / 2);
        Doll.draw(g, x + 18, y + 3, 1.15f, open);
        Money.text(g, f, "$25M", x + 40, y + 5, 1.3f, Money.GREEN);
        g.text(f, "= 20 jumping", x + 40, y + 19, 0xFFFFFFFF, true);
        g.text(f, "jacks", x + 40, y + 29, 0xFFFFFFFF, true);
    }

    public static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        Font f = mc.font;
        long now = System.currentTimeMillis();
        int W = g.guiWidth(), H = g.guiHeight();

        if (active) {
            long since = now - lastJump;
            float open = lastJump == 0 ? 0 : (since < 700 ? (float) Math.sin(Math.PI * since / 700.0) : 0);
            int pw = 166, ph = 208;
            int px = W - pw - 12, py = H / 2 - ph / 2;
            PayGames.payerChip(g, px - 2, py - 26, donor, amount);
            panel(g, px, py, pw, ph, 0xFFFFD700);
            Money.centered(g, f, "JUMPING JACKS", px + pw / 2, py + 8, 1.2f, 0xFFFFD700);
            Doll.draw(g, px + pw / 2f, py + 26, 3f, open);

            // 25 segment progress bar
            int cellW = 6, gap = 1, bx = px + (pw - (GOAL * (cellW + gap) - gap)) / 2, by = py + 130;
            for (int i = 0; i < GOAL; i++) {
                int c = i < jumps ? 0xFF55FF55 : 0xFF2A2A3A;
                g.fill(bx + i * (cellW + gap), by, bx + i * (cellW + gap) + cellW, by + 10, c);
            }
            Money.centered(g, f, jumps + " / " + GOAL, px + pw / 2, py + 148, 1.8f, 0xFFFFFFFF);

            long left = Math.max(0, cooldownUntil - now);
            int bw = pw - 20;
            g.fill(px + 10, py + 176, px + 10 + bw, py + 184, 0xFF222233);
            g.fill(px + 10, py + 176, px + 10 + (int) (bw * (1 - left / (double) COOLDOWN)), py + 184,
                left > 0 ? 0xFFFF5555 : 0xFF55FF55);
            Money.centered(g, f, left > 0 ? String.format("wait %.1fs", left / 1000.0) : "JUMP!", px + pw / 2, py + 190, 1f,
                left > 0 ? 0xFFFFAAAA : 0xFF55FF55);

            long intro = now - startAt;
            if (intro < 3200) {
                int a = (int) (255 * Math.min(1.0, (3200 - intro) / 900.0));
                int col = (a << 24) | 0xFFFFFF;
                Money.centered(g, f, "JUMPING JACK CHALLENGE", W / 2, H / 4, 3f, (a << 24) | 0xFFD700);
                g.centeredText(f, donor + " paid you", W / 2, H / 4 + 32, col);
                Money.drawCentered(g, f, amount, W / 2, H / 4 + 44, 2f, col);
            }
        }

        if (doneAt != 0 && now - doneAt < 4000) {
            Money.centered(g, f, "COMPLETE!", W / 2, H / 3, 4f, 0xFF55FF55);
            double t = (now - doneAt) / 1000.0;
            for (int i = 0; i < 100; i++) {
                long s = i * 2654435761L;
                int cx = (int) (Math.abs(s) % W);
                int cy = (int) (Math.abs(s >> 8) % (H / 3) + t * (70 + (i % 7) * 25)) - 20;
                if (cy < H) g.fill(cx, cy, cx + 3, cy + 3, 0xFF000000 | Mth.hsvToRgb((i * 0.07f) % 1f, 0.8f, 1f));
            }
        }
    }
}
