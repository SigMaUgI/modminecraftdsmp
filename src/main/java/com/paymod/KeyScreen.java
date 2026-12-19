package com.paymod;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A small window to paste Claudity's brain key into (no commands needed). */
public class KeyScreen extends Screen {
    private EditBox box;

    public KeyScreen() { super(Component.literal("Claudity key")); }

    @Override
    protected void init() {
        clearWidgets();
        int w = 320, x = width / 2 - w / 2, y = height / 2 + 6;
        box = new EditBox(font, x, y, w, 20, Component.literal("API key"));
        box.setMaxLength(300);
        box.setHint(Component.literal("paste your key here (Ctrl+V)"));
        addRenderableWidget(box);
        setFocused(box);
        box.setFocused(true);
        addRenderableWidget(Button.builder(Component.literal("Save"), b -> save()).bounds(x, y + 28, 154, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose()).bounds(x + 166, y + 28, 154, 20).build());
    }

    private void save() {
        String k = box.getValue().trim();
        if (k.isEmpty()) return;
        Config.d.apiKey = k;
        Config.save();
        Pet.say("Key saved. Say hey claude and talk to me!", "happy");
        Voice.speak("Key saved. Say hey claude and talk to me!", "happy");
        onClose();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        super.extractRenderState(g, mx, my, dt);
        int cx = width / 2, y = height / 2 - 78;
        long now = System.currentTimeMillis();
        Fx.rainbowBorder(g, cx - 176, y - 12, 352, 164, 2, now);
        g.fillGradient(cx - 175, y - 11, cx + 175, y + 151, 0xF01C1236, 0xF00A0618);
        Rainbow.drawCentered(g, font, "CLAUDITY'S BRAIN KEY", cx, y - 2, 1.6f);
        g.centeredText(font, "He needs this to think and answer you (it's how he talks to Claude).", cx, y + 20, 0xFFDDDDEE);
        g.centeredText(font, "1. Go to  console.anthropic.com  and sign in", cx, y + 36, 0xFFAAAAC8);
        g.centeredText(font, "2. Click  API Keys  >  Create Key  and copy it", cx, y + 48, 0xFFAAAAC8);
        g.centeredText(font, "3. Paste it below and press Save", cx, y + 60, 0xFFAAAAC8);
        g.centeredText(font, "(Your claude.ai chat plan is separate; this key is its own thing.)", cx, y + 74, 0xFF7C7C98);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
