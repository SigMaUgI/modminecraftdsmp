package com.paymod;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Type your text in real text boxes (Enter = next line), click Done, then place it. Preview is rainbow. */
public class TextsScreen extends Screen {
    private final List<EditBox> boxes = new ArrayList<>();
    private final List<String> keep = new ArrayList<>(List.of(""));

    public TextsScreen() { super(Component.literal("Texts")); }

    @Override
    protected void init() {
        boxes.clear();
        clearWidgets();
        int bx = width / 2 - 150;
        for (int i = 0; i < keep.size(); i++) {
            EditBox b = new EditBox(font, bx, 40 + i * 24, 300, 20, Component.literal("line " + (i + 1)));
            b.setMaxLength(60);
            b.setValue(keep.get(i));
            boxes.add(b);
            addRenderableWidget(b);
        }
        EditBox last = boxes.get(boxes.size() - 1);
        setFocused(last);
        last.setFocused(true);
        addRenderableWidget(Button.builder(Component.literal("+ New line"), b -> newLine())
            .bounds(bx, height - 36, 90, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> done())
            .bounds(width / 2 + 60, height - 36, 90, 20).build());
    }

    private void sync() {
        keep.clear();
        for (EditBox b : boxes) keep.add(b.getValue());
    }

    private void newLine() {
        sync();
        if (keep.size() < 8) keep.add("");
        init();
    }

    private void done() {
        sync();
        List<String> out = new ArrayList<>(keep);
        while (!out.isEmpty() && out.getLast().isBlank()) out.removeLast();
        if (out.isEmpty()) { onClose(); return; }
        Minecraft.getInstance().gui.setScreen(new PlaceScreen(out));
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        int k = e.key();
        if (k == InputConstants.KEY_RETURN || k == InputConstants.KEY_NUMPADENTER) {
            newLine();
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        super.extractRenderState(g, mx, my, dt);
        g.centeredText(font, "Type your text - Enter = new line - Done = place it", width / 2, 18, 0xFFFFFFFF);
        List<String> live = new ArrayList<>();
        for (EditBox b : boxes) live.add(b.getValue());
        g.text(font, "Preview:", width / 2 - 150, 40 + boxes.size() * 24 + 6, 0xFFAAAAAA, true);
        TextStore.drawLines(g, live, width / 2 - 150, 40 + boxes.size() * 24 + 20);
    }
}
