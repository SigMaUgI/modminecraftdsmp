package com.paymod;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Write your text. Every line sits in the MIDDLE of its box, in rainbow. Enter = new line, Done = place it.
 * (Real text boxes do the typing in the background; the pretty centered version is drawn on top.)
 */
public class TextsScreen extends Screen {
    private static final int BW = 360, ROW = 28;
    private final List<EditBox> boxes = new ArrayList<>();
    private final List<String> keep = new ArrayList<>(List.of(""));
    private int focus;

    public TextsScreen() { super(Component.literal("Texts")); }

    private int top() { return 54; }

    @Override
    protected void init() {
        boxes.clear();
        clearWidgets();
        int bx = width / 2 - BW / 2;
        for (int i = 0; i < keep.size(); i++) {
            EditBox b = new EditBox(font, bx, top() + i * ROW, BW, 22, Component.literal("line " + (i + 1)));
            b.setMaxLength(60);
            b.setValue(keep.get(i));
            boxes.add(b);
            addWidget(b);       // not drawn: I draw it centered myself
        }
        focus = Math.min(focus, boxes.size() - 1);
        if (focus < 0) focus = 0;
        focusBox(focus);
        int by = height - 34;
        addRenderableWidget(Button.builder(Component.literal("+ New line"), b -> newLine()).bounds(width / 2 - 155, by, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose()).bounds(width / 2 - 50, by, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done  >"), b -> done()).bounds(width / 2 + 55, by, 100, 20).build());
    }

    private void focusBox(int i) {
        focus = i;
        for (int k = 0; k < boxes.size(); k++) boxes.get(k).setFocused(k == i);
        if (i >= 0 && i < boxes.size()) setFocused(boxes.get(i));
    }

    private void sync() {
        keep.clear();
        for (EditBox b : boxes) keep.add(b.getValue());
    }

    private void newLine() {
        sync();
        if (keep.size() < 8) keep.add("");
        focus = keep.size() - 1;
        init();
    }

    private void done() {
        sync();
        List<String> out = new ArrayList<>(keep);
        while (!out.isEmpty() && out.getLast().isBlank()) out.removeLast();
        if (out.isEmpty()) { Dbg.chat("§e[Utilities] Type something first."); return; }
        Dbg.log("texts: done, " + out.size() + " line(s)");
        Minecraft.getInstance().gui.setScreen(new PlaceScreen(out));
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        int k = e.key();
        if (k == InputConstants.KEY_RETURN || k == InputConstants.KEY_NUMPADENTER) { newLine(); return true; }
        if (k == InputConstants.KEY_UP && focus > 0) { focusBox(focus - 1); return true; }
        if (k == InputConstants.KEY_DOWN && focus < boxes.size() - 1) { focusBox(focus + 1); return true; }
        return super.keyPressed(e);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (super.mouseClicked(e, dbl)) return true;     // buttons
        if (e.button() == 0) {
            int bx = width / 2 - BW / 2;
            for (int i = 0; i < boxes.size(); i++) {
                int y = top() + i * ROW;
                if (e.x() >= bx && e.x() <= bx + BW && e.y() >= y && e.y() <= y + 22) { focusBox(i); return true; }
            }
        }
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        super.extractRenderState(g, mx, my, dt);
        long now = System.currentTimeMillis();
        Rainbow.drawCentered(g, font, "WRITE YOUR TEXT", width / 2, 16, 2f);
        g.centeredText(font, "Enter = new line   |   click a line to edit it   |   Done = place it on your screen", width / 2, 36, 0xFFAAAAC8);

        int bx = width / 2 - BW / 2;
        for (int i = 0; i < boxes.size(); i++) {
            int y = top() + i * ROW;
            boolean foc = i == focus;
            if (foc) Fx.rainbowBorder(g, bx, y, BW, 22, 2, now);
            else g.fill(bx - 1, y - 1, bx + BW + 1, y + 23, 0xFF3A2E60);
            g.fillGradient(bx, y, bx + BW, y + 22, 0xFF1E1638, 0xFF120C24);
            String v = boxes.get(i).getValue();
            // centered text in the middle of the box
            if (v.isEmpty()) {
                if (!foc || (now / 500) % 2 == 0) g.centeredText(font, foc ? "type here..." : "(empty line)", width / 2, y + 7, 0xFF5E5A78);
                if (foc && (now / 500) % 2 == 0) g.fill(width / 2, y + 5, width / 2 + 1, y + 17, 0xFFFFFFFF);
            } else {
                TextStore.drawLines(g, List.of(v), width / 2, y + 3, 1.3f);
                if (foc && (now / 500) % 2 == 0) {
                    int cx = width / 2 + (int) (font.width(v) * 1.3f / 2) + 2;
                    g.fill(cx, y + 4, cx + 1, y + 18, 0xFFFFFFFF);
                }
            }
        }

        int py = top() + boxes.size() * ROW + 8;
        g.centeredText(font, "Preview (this is how it looks on your screen)", width / 2, py, 0xFF8888AA);
        List<String> live = new ArrayList<>();
        for (EditBox b : boxes) live.add(b.getValue());
        TextStore.drawLines(g, live, width / 2, py + 16, TextStore.SCALE);
    }
}
