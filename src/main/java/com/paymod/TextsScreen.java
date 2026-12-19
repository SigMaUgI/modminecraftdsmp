package com.paymod;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Multi-line rainbow text editor. Enter = next line, Done = go place it. */
public class TextsScreen extends Screen {
    private final List<StringBuilder> lines = new ArrayList<>(List.of(new StringBuilder()));

    public TextsScreen() { super(Component.literal("Texts")); }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> done())
            .bounds(width / 2 - 50, height - 36, 100, 20).build());
    }

    private void done() {
        List<String> out = new ArrayList<>();
        for (StringBuilder sb : lines) out.add(sb.toString());
        while (!out.isEmpty() && out.getLast().isBlank()) out.removeLast();
        if (out.isEmpty()) { onClose(); return; }
        minecraft.setScreen(new PlaceScreen(out));
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER) {
            if (lines.size() < 12) lines.add(new StringBuilder());
            return true;
        }
        if (e.key() == GLFW.GLFW_KEY_BACKSPACE) {
            StringBuilder cur = lines.getLast();
            if (cur.length() > 0) cur.deleteCharAt(cur.length() - 1);
            else if (lines.size() > 1) lines.removeLast();
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        StringBuilder cur = lines.getLast();
        if (cur.length() < 60 && e.codepoint() >= 32) { cur.appendCodePoint(e.codepoint()); return true; }
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        Rainbow.drawCentered(g, font, "Type your text - Enter = new line", width / 2, 20, 1.5f);
        int bx = width / 2 - 170, by = 50, bw = 340, bh = height - 100;
        g.fill(bx - 2, by - 2, bx + bw + 2, by + bh + 2, Rainbow.color(System.currentTimeMillis() / 1500.0));
        g.fill(bx, by, bx + bw, by + bh, 0xF0101018);
        List<String> view = new ArrayList<>();
        for (StringBuilder sb : lines) view.add(sb.toString());
        TextStore.drawLines(g, view, bx + 8, by + 8);
        if ((System.currentTimeMillis() / 450) % 2 == 0) {
            int cy = by + 8 + (lines.size() - 1) * 10;
            int cx = bx + 8 + font.width(lines.getLast().toString());
            g.fill(cx, cy - 1, cx + 1, cy + 9, 0xFFFFFFFF);
        }
    }
}
