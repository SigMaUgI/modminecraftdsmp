package com.paymod;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** "Are you sure you want to give X $Y?"  Yes / No. Every /pay goes through this. */
public class ConfirmPayScreen extends Screen {
    /** True while we re-send a confirmed command, so it isn't intercepted again. */
    public static volatile boolean bypass = false;

    private final String user, raw, command, tag;
    private final long amount;
    private final long opened = System.currentTimeMillis();
    private int px, py;
    private static final int PW = 300, PH = 150;

    private Runnable onYes, onCancel;
    private boolean decided;

    public ConfirmPayScreen(String user, long amount, String raw, String command, String tag, Runnable onYes, Runnable onCancel) {
        this(user, amount, raw, command, tag);
        this.onYes = onYes;
        this.onCancel = onCancel;
    }

    public ConfirmPayScreen(String user, long amount, String raw, String command, String tag) {
        super(Component.literal("Confirm payment"));
        this.user = user;
        this.amount = amount;
        this.raw = raw;
        this.command = command;
        this.tag = tag;
    }

    @Override
    protected void init() {
        clearWidgets();
        px = width / 2 - PW / 2;
        py = height / 2 - PH / 2;
        int by = py + PH - 36;
        // real (hidden) vanilla buttons on top of my drawing, so clicking always works
        addWidget(Button.builder(Component.literal("Yes"), b -> yes()).bounds(px + 20, by, 120, 24).build());
        addWidget(Button.builder(Component.literal("No"), b -> no()).bounds(px + PW - 140, by, 120, 24).build());
    }

    private void yes() {
        if (!yesReady()) return;
        Dbg.log("confirm: YES -> /" + command);
        decided = true;
        onClose();
        send(command);
        if (onYes != null) onYes.run();
    }

    @Override
    public void removed() {
        super.removed();
        if (!decided && onCancel != null) { decided = true; onCancel.run(); }   // No / Esc
    }

    private void no() {
        Dbg.log("confirm: NO");
        onClose();
    }

    private boolean yesReady() { return System.currentTimeMillis() - opened > 800; }

    private boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx <= x + w && my >= y && my <= y + h; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        super.extractRenderState(g, mx, my, dt);
        long now = System.currentTimeMillis();
        Fx.rainbowBorder(g, px, py, PW, PH, 2, now);
        g.fillGradient(px, py, px + PW, py + PH, 0xF0241A3A, 0xF00C0818);
        Fx.sheen(g, px, py, PW, PH, now);
        Fx.sparkles(g, px, py, PW, PH, 14, now);

        Money.centered(g, font, tag == null ? "CONFIRM PAYMENT" : "CONFIRM  [" + tag + "]", px + PW / 2, py + 8, 1.4f, 0xFFFFD700);
        Heads.draw(g, user, px + 16, py + 34, 40);
        g.text(font, "Are you sure you want to give", px + 66, py + 36, 0xFFDDDDDD, true);
        Money.text(g, font, user, px + 66, py + 49, 1.4f, 0xFFFFFFFF);
        if (amount >= 0) {
            Money.draw(g, font, amount, px + 66, py + 68, 1.8f, 0xFFFFFFFF);
            g.text(font, "(" + String.format("%,d", amount) + ")", px + 66 + Money.width(font, amount, 1.8f) + 6, py + 74, 0xFF888888, true);
        } else {
            Money.text(g, font, raw, px + 66, py + 68, 1.8f, 0xFFFF8888);
        }
        g.text(font, "?", px + PW - 20, py + 68, 0xFFDDDDDD, true);

        int by = py + PH - 36, bw = 120, bh = 24;
        boolean ready = yesReady();
        int yx = px + 20, nx = px + PW - 20 - bw;
        boolean hy = ready && in(mx, my, yx, by, bw, bh), hn = in(mx, my, nx, by, bw, bh);
        g.fill(yx, by, yx + bw, by + bh, ready ? (hy ? 0xFF3FD97A : 0xFF2E9E4F) : 0xFF3A3A44);
        g.centeredText(font, ready ? "YES, SEND IT  (Y)" : "wait...", yx + bw / 2, by + 8, 0xFFFFFFFF);
        g.fill(nx, by, nx + bw, by + bh, hn ? 0xFFE0485A : 0xFF9E2E3A);
        g.centeredText(font, "NO  (N)", nx + bw / 2, by + 8, 0xFFFFFFFF);
        if (hy) Fx.rainbowBorder(g, yx, by, bw, bh, 1, now);
        if (hn) Fx.rainbowBorder(g, nx, by, bw, bh, 1, now);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (super.mouseClicked(e, dbl)) return true;        // the vanilla buttons
        if (e.button() != 0) return true;
        int by = py + PH - 36, bw = 120, bh = 24;
        if (in(e.x(), e.y(), px + 20, by, bw, bh)) { yes(); return true; }
        if (in(e.x(), e.y(), px + PW - 20 - bw, by, bw, bh)) { no(); return true; }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == InputConstants.KEY_N) { no(); return true; }
        if (e.key() == InputConstants.KEY_Y) { yes(); return true; }
        return super.keyPressed(e);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    public static void send(String cmd) {
        var conn = Minecraft.getInstance().getConnection();
        if (conn == null) return;
        bypass = true;
        try { conn.sendCommand(cmd); } finally { bypass = false; }
    }
}
