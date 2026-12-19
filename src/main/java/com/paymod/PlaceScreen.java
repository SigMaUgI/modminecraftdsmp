package com.paymod;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Free cursor: text follows the mouse, left-click drops it there for good. */
public class PlaceScreen extends Screen {
    private final List<String> lines;

    public PlaceScreen(List<String> lines) {
        super(Component.literal("Place text"));
        this.lines = lines;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float dt) { /* keep the world visible */ }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        Rainbow.drawCentered(g, font, "Left-click to place your text  (Esc = cancel)", width / 2, 12, 1f);
        TextStore.drawLines(g, lines, mx, my);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (e.button() == 0) {
            TextStore.add(lines, (float) (e.x() / width), (float) (e.y() / height));
            onClose();
            return true;
        }
        return false;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
