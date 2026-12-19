package com.paymod;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Free cursor: your text hangs in the middle of the cursor, left-click drops it there for good. */
public class PlaceScreen extends Screen {
    private final List<String> lines;
    private int lastX, lastY;
    private boolean placed;

    public PlaceScreen(List<String> lines) {
        super(Component.literal("Place text"));
        this.lines = lines;
    }

    @Override
    protected void init() {
        clearWidgets();
        lastX = width / 2;
        lastY = height / 2;
        // one invisible full-screen vanilla button: a click anywhere places the text (vanilla click handling = reliable)
        addWidget(Button.builder(Component.literal("place"), b -> place(lastX, lastY)).bounds(0, 0, width, height).build());
    }

    private void place(double x, double y) {
        if (placed) return;
        placed = true;
        double top = y - lines.size() * 11 * TextStore.SCALE / 2.0;
        TextStore.add(lines, (float) (x / width), (float) (top / height));
        Dbg.chat("§a[Utilities] Text placed and saved. It will be here every time you join.");
        onClose();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float dt) { /* keep the world visible */ }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        lastX = mx;
        lastY = my;
        g.fillGradient(0, 0, width, 30, 0x99000000, 0x00000000);
        g.centeredText(font, "Move the mouse, LEFT-CLICK to place your text   (Esc = cancel)", width / 2, 10, 0xFFFFFFFF);
        int h = lines.size() * 11;
        TextStore.drawLines(g, lines, mx, my - (int) (h * TextStore.SCALE / 2), TextStore.SCALE);
        g.fill(mx - 4, my, mx + 5, my + 1, 0xAAFFFFFF);
        g.fill(mx, my - 4, mx + 1, my + 5, 0xAAFFFFFF);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (super.mouseClicked(e, dbl)) return true;       // the invisible button
        if (e.button() == 0) { place(e.x(), e.y()); return true; }
        return false;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
