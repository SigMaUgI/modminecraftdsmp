package com.paymod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * A flat "paper doll" of YOUR real skin that does jumping jacks.
 * Cut from the skin texture: head, body, arms and legs, with arms/legs rotated around the shoulders/hips.
 * Height is 32 skin-pixels * scale.
 */
public final class Doll {
    private Doll() {}

    private static void part(GuiGraphicsExtractor g, Identifier tex, int x, int y, int u, int v, int w, int h) {
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, (float) u, (float) v, w, h, 64, 64);
    }

    private static void rotated(GuiGraphicsExtractor g, Identifier tex, float px, float py, float angle,
                                int x, int y, int u, int v, int w, int h) {
        g.pose().pushMatrix();
        g.pose().translate(px, py);
        g.pose().rotate(angle);
        g.pose().translate(-px, -py);
        part(g, tex, x, y, u, v, w, h);
        g.pose().popMatrix();
    }

    /** open: 0 = standing, 1 = arms up and legs apart. cx = horizontal centre, top = top of the head. */
    public static void draw(GuiGraphicsExtractor g, float cx, float top, float s, float open) {
        var p = Minecraft.getInstance().player;
        if (p == null) return;
        var skin = p.getSkin();
        Identifier tex = skin.body().texturePath();
        float hop = -open * 3f;
        float arm = (float) Math.toRadians(5 + 160 * open);
        float leg = (float) Math.toRadians(3 + 17 * open);

        g.pose().pushMatrix();
        g.pose().translate(cx, top + hop * s);
        g.pose().scale(s, s);
        // legs (viewer-left = the player's right leg)
        rotated(g, tex, -2, 20, leg, -4, 20, 4, 20, 4, 12);
        rotated(g, tex, 2, 20, -leg, 0, 20, 20, 52, 4, 12);
        // body
        part(g, tex, -4, 8, 20, 20, 8, 12);
        // arms
        rotated(g, tex, -5, 10, arm, -8, 8, 44, 20, 4, 12);
        rotated(g, tex, 5, 10, -arm, 4, 8, 36, 52, 4, 12);
        // head + hat layer
        part(g, tex, -4, 0, 8, 8, 8, 8);
        part(g, tex, -4, 0, 40, 8, 8, 8);
        g.pose().popMatrix();
    }
}
