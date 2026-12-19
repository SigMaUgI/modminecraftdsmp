package com.paymod;

import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Top 3 donators standing on gold (3rd), diamond (2nd) and netherite (1st) block towers. */
public class PodiumScreen extends Screen {
    public PodiumScreen() { super(Component.literal("Top Donators")); }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        g.fillGradient(0, 0, width, height, 0xE0100C30, 0xF0000000);
        long now = System.currentTimeMillis();
        Fx.aurora(g, width, height, now);
        for (int i = 0; i < 40; i++) {
            long s = i * 104729L;
            int sx = (int) (Math.abs(s * 31) % width);
            int sy = (int) ((Math.abs(s * 17) + now / (20 + i % 5 * 6)) % height);
            g.fill(sx, sy, sx + 2, sy + 2, 0x66FFFFFF);
        }
        Money.centered(g, font, "TOP DONATORS", width / 2, 12, 2.5f, 0xFFFFD700);

        List<Map.Entry<String, Long>> top = Donations.top(3);
        int bs = Math.max(16, Math.min(32, (height - 170) / 4));
        int base = height - 30;
        int gap = Math.max(bs * 4, 120);

        // index 0 = 1st place (center), 1 = 2nd (left), 2 = 3rd (right)
        int[] order = {1, 0, 2};
        Item[] blocks = {Items.NETHERITE_BLOCK, Items.DIAMOND_BLOCK, Items.GOLD_BLOCK};
        int[] blocksHigh = {4, 3, 2};
        int[] colors = {0xFFFFD700, 0xFFC0F0FF, 0xFFCD7F32};
        String[] labels = {"1ST", "2ND", "3RD"};

        g.fill(width / 2 - gap * 2, base, width / 2 + gap * 2, base + 2, 0xFF555555);
        g.fillGradient(width / 2 - 26, 40, width / 2 + 26, base, 0x00FFD700, 0x30FFD700);
        Fx.sparkles(g, width / 2 - gap * 2, 40, gap * 4, base - 40, 40, now);

        for (int slot = 0; slot < 3; slot++) {
            int place = order[slot];
            int cx = width / 2 + (slot - 1) * gap;
            int n = blocksHigh[place];
            ItemStack stack = new ItemStack(blocks[place]);
            for (int b = 0; b < n; b++) {
                int by = base - (b + 1) * bs;
                g.pose().pushMatrix();
                g.pose().translate(cx - bs / 2f, by);
                g.pose().scale(bs / 16f, bs / 16f);
                g.item(stack, 0, 0);
                g.pose().popMatrix();
            }
            int topY = base - n * bs;
            boolean has = place < top.size();
            String name = has ? top.get(place).getKey() : "???";

            int hs = 28;
            int bob = (int) (Math.sin(now / 300.0 + place) * 3);
            int hy = topY - hs - 2 - Math.abs(bob);
            if (has) Heads.draw(g, name, cx - hs / 2, hy, hs);
            else g.fill(cx - hs / 2, hy, cx + hs / 2, hy + hs, 0xFF333333);
            if (place == 0 && has) {
                int cy = hy - 8;
                g.fill(cx - 10, cy + 4, cx + 10, cy + 8, 0xFFFFD700);
                g.fill(cx - 10, cy, cx - 6, cy + 4, 0xFFFFD700);
                g.fill(cx - 2, cy - 2, cx + 2, cy + 4, 0xFFFFD700);
                g.fill(cx + 6, cy, cx + 10, cy + 4, 0xFFFFD700);
            }
            int ty = hy - 12;
            if (has) Money.drawCentered(g, font, top.get(place).getValue(), cx, ty, 1.2f, 0xFFFFFFFF);
            else g.centeredText(font, "-", cx, ty, 0xFF888888);
            g.centeredText(font, name, cx, ty - 11, colors[place]);
            g.centeredText(font, labels[place], cx, ty - 22, colors[place]);
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
