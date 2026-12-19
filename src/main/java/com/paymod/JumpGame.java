package com.paymod;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** /paygames: top-left "25M$" icon; a 24M-26M payment starts 25 cooldown-limited jumping jacks in locked third person. */
public final class JumpGame {
    public static boolean enabled = false;
    public static boolean active = false;

    private static final int GOAL = 25;
    private static final long COOLDOWN = 2500;
    private static int jumps;
    private static long cooldownUntil, lastJump, doneAt;
    private static boolean wasGround;
    private static float lockYaw, lockPitch = 12f;
    private static CameraType prevCamera;

    private JumpGame() {}

    public static void start() {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled || active || mc.player == null) return;
        active = true;
        jumps = 0;
        cooldownUntil = 0;
        lastJump = 0;
        prevCamera = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        lockYaw = mc.player.getYRot();
        wasGround = mc.player.onGround();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f));
    }

    private static void finish(boolean success) {
        Minecraft mc = Minecraft.getInstance();
        active = false;
        if (prevCamera != null) mc.options.setCameraType(prevCamera);
        if (success) {
            doneAt = System.currentTimeMillis();
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1f));
        }
    }

    /** Called at the START of every client tick. */
    public static void tick(Minecraft mc) {
        if (!active) return;
        var p = mc.player;
        if (p == null) { finish(false); return; }
        p.setYRot(lockYaw);
        p.setXRot(lockPitch);
        p.yRotO = lockYaw;
        p.xRotO = lockPitch;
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
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1f + jumps * 0.02f));
            if (jumps >= GOAL) finish(true);
        }
        wasGround = ground;
    }

    // ---------------------------------------------------------------- drawing

    private static void line(GuiGraphicsExtractor g, float x1, float y1, float x2, float y2, int th, int c) {
        int steps = (int) Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        steps = Math.max(1, steps);
        for (int i = 0; i <= steps; i++) {
            int x = Math.round(x1 + (x2 - x1) * i / steps);
            int y = Math.round(y1 + (y2 - y1) * i / steps);
            g.fill(x, y, x + th, y + th, c);
        }
    }

    /** open: 0 = arms/legs together, 1 = arms up, legs apart. cx = center x, top = top y. */
    private static void jack(GuiGraphicsExtractor g, float cx, float top, float s, float open, int color, int th) {
        float hop = -open * 4 * s / 2f;
        float y = top + hop;
        int hs = Math.max(4, (int) (9 * s));
        g.fill((int) (cx - hs / 2f), (int) y, (int) (cx + hs / 2f), (int) (y + hs), color);
        float neck = y + hs, shoulder = neck + 2 * s, hip = neck + 16 * s;
        line(g, cx, neck, cx, hip, th, color);
        double armA = Math.toRadians(20 + 140 * open);
        double legA = Math.toRadians(6 + 28 * open);
        float armL = 13 * s, legL = 18 * s;
        for (int d = -1; d <= 1; d += 2) {
            line(g, cx, shoulder, (float) (cx + d * Math.sin(armA) * armL), (float) (shoulder + Math.cos(armA) * armL), th, color);
            line(g, cx, hip, (float) (cx + d * Math.sin(legA) * legL), (float) (hip + Math.cos(legA) * legL), th, color);
        }
    }

    public static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        Font f = mc.font;
        long now = System.currentTimeMillis();

        if (enabled && !active) {
            float open = (float) ((Math.sin(now / 220.0) + 1) / 2);
            g.fill(4, 4, 80, 38, 0xA0000000);
            jack(g, 20, 7, 0.8f, open, Rainbow.at(0), 2);
            Rainbow.draw(g, f, "25M$", 42, 15, 1.4f);
        }

        if (active) {
            int W = g.guiWidth(), H = g.guiHeight();
            long since = now - lastJump;
            float open = lastJump == 0 ? 0 : (since < 650 ? (float) Math.sin(Math.PI * since / 650.0) : 0);
            int bx = W - 110, by = H / 2 - 70;
            g.fill(bx - 8, by - 8, bx + 100, by + 140, 0xB0000000);
            jack(g, bx + 46, by + 22, 2.2f, open, Rainbow.at((int) (now / 60)), 4);
            Rainbow.drawCentered(g, f, "JUMPING JACKS", bx + 46, by - 2, 0.9f);
            Rainbow.drawCentered(g, f, jumps + " / " + GOAL, bx + 46, by + 100, 1.8f);
            long left = Math.max(0, cooldownUntil - now);
            int bw = 90;
            g.fill(bx + 1, by + 122, bx + 1 + bw, by + 130, 0xFF222222);
            g.fill(bx + 1, by + 122, bx + 1 + (int) (bw * (1 - left / (double) COOLDOWN)), by + 130,
                left > 0 ? 0xFFFF5555 : 0xFF55FF55);
            g.centeredText(f, left > 0 ? String.format("wait %.1fs", left / 1000.0) : "JUMP!", bx + 46, by + 113, 0xFFFFFFFF);
            g.fill(0, 0, W, 3, Rainbow.at(0));
            g.fill(0, H - 3, W, H, Rainbow.at(10));
        }

        if (now - doneAt < 3500 && doneAt != 0) {
            Rainbow.drawCentered(g, f, "COMPLETE!", g.guiWidth() / 2, g.guiHeight() / 3, 4f);
        }
    }
}
