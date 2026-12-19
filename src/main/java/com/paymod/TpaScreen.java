package com.paymod;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The $500M window: Accept (/tpa name) / Later (copies it) / No. */
public class TpaScreen extends Screen {
    private final String user;
    private final long opened = System.currentTimeMillis();
    private int px, py;
    private static final int PW = 330, PH = 140, BW = 96, BH = 24, GAP = 11;

    public TpaScreen(String user) {
        super(Component.literal("Teleport"));
        this.user = user;
    }

    @Override
    protected void init() {
        clearWidgets();
        px = width / 2 - PW / 2;
        py = height / 2 - PH / 2;
        int by = py + PH - 36;
        addWidget(Button.builder(Component.literal("Accept"), b -> accept()).bounds(bx(0), by, BW, BH).build());
        addWidget(Button.builder(Component.literal("Later"), b -> later()).bounds(bx(1), by, BW, BH).build());
        addWidget(Button.builder(Component.literal("No"), b -> onClose()).bounds(bx(2), by, BW, BH).build());
    }

    private int bx(int i) { return px + 15 + i * (BW + GAP); }

    private boolean ready() { return System.currentTimeMillis() - opened > 800; }

    private void accept() {
        if (!ready()) return;
        onClose();
        ConfirmPayScreen.send("tpa " + user);
        Dbg.chat("Sent /tpa " + user);
    }

    private void later() {
        TpActions.copy("/tpa " + user);
        Dbg.chat("Copied  /tpa " + user + "  - paste it in chat when you want to go.");
        onClose();
    }

    private boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx <= x + w && my >= y && my <= y + h; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        super.extractRenderState(g, mx, my, dt);
        long now = System.currentTimeMillis();
        Fx.rainbowBorder(g, px, py, PW, PH, 2, now);
        g.fillGradient(px, py, px + PW, py + PH, 0xF03B2766, 0xF01A1038);
        Fx.sheen(g, px, py, PW, PH, now);
        Fx.sparkles(g, px, py, PW, PH, 14, now);
        Money.centered(g, font, "$500M TELEPORT", px + PW / 2, py + 8, 1.5f, 0xFFFFD700);
        Heads.draw(g, user, px + 16, py + 34, 40);
        Money.text(g, font, user, px + 66, py + 36, 1.6f, 0xFFFFFFFF);
        Money.text(g, font, "paid you $500M. Teleport to them?", px + 66, py + 56, 1.0f, 0xFFFFFFFF);
        Money.text(g, font, "/tpa " + user, px + 66, py + 69, 1.0f, 0xFF55FF55);

        int by = py + PH - 36;
        String[] labels = {ready() ? "ACCEPT (Y)" : "wait...", "LATER (L)", "NO (N)"};
        int[] cols = {0xFF2E9E4F, 0xFF3F6FD9, 0xFF9E2E3A};
        for (int i = 0; i < 3; i++) {
            boolean hov = in(mx, my, bx(i), by, BW, BH) && (i != 0 || ready());
            int c = (i == 0 && !ready()) ? 0xFF3A3A44 : cols[i];
            g.fill(bx(i), by, bx(i) + BW, by + BH, hov ? (c | 0x00303030) : c);
            Money.centered(g, font, labels[i], bx(i) + BW / 2, by + 8, 1.0f, 0xFFFFFFFF);
            if (hov) Fx.rainbowBorder(g, bx(i), by, BW, BH, 1, now);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (super.mouseClicked(e, dbl)) return true;
        if (e.button() != 0) return true;
        int by = py + PH - 36;
        if (in(e.x(), e.y(), bx(0), by, BW, BH)) accept();
        else if (in(e.x(), e.y(), bx(1), by, BW, BH)) later();
        else if (in(e.x(), e.y(), bx(2), by, BW, BH)) onClose();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == InputConstants.KEY_Y) { accept(); return true; }
        if (e.key() == InputConstants.KEY_L) { later(); return true; }
        if (e.key() == InputConstants.KEY_N) { onClose(); return true; }
        return super.keyPressed(e);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
