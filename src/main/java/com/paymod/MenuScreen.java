package com.paymod;

import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Items;

/** Press J. Animated rainbow menu with categories on the left and switches on the right. */
public class MenuScreen extends Screen {
    private record Row(int x, int y, int w, int h, String label, Runnable act, BooleanSupplier on, String desc) {}

    private static final String[] TABS = {"Donations", "Texts", "Pay Games", "Settings"};
    private static final net.minecraft.world.item.Item[] ICONS =
        {Items.GOLD_INGOT, Items.NAME_TAG, Items.RABBIT_FOOT, Items.COMPARATOR};
    private static final long[] MINS = {100_000L, 1_000_000L, 5_000_000L, 10_000_000L, 25_000_000L};
    private static int tab = 0;
    private static final int PW = 420, PH = 285;

    private final List<Row> rows = new ArrayList<>();
    private final Map<String, Float> knob = new HashMap<>();
    private final long opened = System.currentTimeMillis();
    private int px, py;
    private Runnable later;   // click actions run on the next tick so the widget list is never changed mid-click

    public MenuScreen() { super(Component.literal("Utilities Dsmp")); }

    @Override
    protected void init() {
        clearWidgets();
        rows.clear();
        px = width / 2 - PW / 2;
        py = height / 2 - PH / 2;
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            addWidget(Button.builder(Component.literal(TABS[i]), b -> later = () -> { tab = idx; click(); init(); })
                .bounds(px + 10, py + 46 + i * 30, 108, 26).build());
        }
        switch (tab) {
            case 0 -> {
                toggle("Donation toasts", () -> Config.d.toasts, v -> Config.d.toasts = v, "Big animated notification top right when someone pays you");
                toggle("Toast sounds", () -> Config.d.toastSound, v -> Config.d.toastSound = v, "Level-up sounds on donations");
                toggle("[2X] [PB] chat buttons", () -> Config.d.payButtons, v -> Config.d.payButtons = v, "Adds clickable buttons next to payments: pay double / pay back");
                button("Toasts from: $" + Donations.fmt(Config.d.minToast) + "  (click to change)", () -> {
                    int i = 0;
                    for (int k = 0; k < MINS.length; k++) if (MINS[k] == Config.d.minToast) i = k;
                    Config.d.minToast = MINS[(i + 1) % MINS.length];
                    Config.save();
                    init();
                }, "Smallest payment that shows a toast");
                button("Test a $5M toast", () -> Donations.handle("Notch", 5_000_000L), "Fake payment, also counts toward the podium");
                button("Open Top Donators podium", () -> Minecraft.getInstance().gui.setScreen(new PodiumScreen()), "Same as /topdonate");
            }
            case 1 -> {
                toggle("Show my texts", () -> Config.d.textsVisible, v -> Config.d.textsVisible = v, "Hide or show every text you placed");
                button("Write a new text", () -> Minecraft.getInstance().gui.setScreen(new TextsScreen()), "Same as /texts");
                button("Delete ALL texts", TextStore::clearAll, "Removes everything. (Right-click a text in chat to delete just one)");
            }
            case 2 -> {
                toggle("Pay games on", () -> Config.d.payIcon, v -> Config.d.payIcon = v, "$25M = 25 jumping jacks, $100M = sky cone build. They queue up if you get paid mid-game");
                button("Test: jumping jacks ($25M)", () -> { Minecraft.getInstance().gui.setScreen(null); PayGames.offer("jump", "Test", 25_000_000L, true); }, "Try it without a payment");
                button("Test: build cone ($100M)", () -> { Minecraft.getInstance().gui.setScreen(null); PayGames.offer("build", "Test", 100_000_000L, true); }, "Client-side only: the server does not see it");
                button("Stop everything and clear the line", PayGames::stopAll, "Ends the game, brings you back and unlocks your camera");
            }
            default -> {
                toggle("Debug messages in chat", () -> Config.d.debug, v -> Config.d.debug = v, "Prints what the mod is doing so problems can be found");
                toggle("Confirm every /pay", () -> Config.d.confirmPay, v -> Config.d.confirmPay = v, "Opens the 'are you sure?' window before any /pay is sent");
                button("Reset donation totals", Donations::resetTotals, "Clears the podium");
                button("Close menu", this::onClose, "");
            }
        }
    }

    private void add(String label, Runnable act, BooleanSupplier on, String desc) {
        int i = rows.size();
        Row r = new Row(px + 128, py + 46 + i * 23, PW - 142, 20, label, act, on, desc);
        rows.add(r);
        addWidget(Button.builder(Component.literal(label), b -> later = () -> { click(); Dbg.log("menu: " + label); act.run(); })
            .bounds(r.x, r.y, r.w, r.h).build());
    }

    @Override
    public void tick() {
        super.tick();
        Runnable r = later;
        later = null;
        if (r != null) r.run();
    }

    private void toggle(String label, BooleanSupplier get, Consumer<Boolean> set, String desc) {
        add(label, () -> { set.accept(!get.getAsBoolean()); Config.save(); }, get, desc);
    }

    private void button(String label, Runnable r, String desc) { add(label, r, null, desc); }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (super.mouseClicked(e, dbl)) return true;
        if (e.button() != 0) return false;
        for (int i = 0; i < TABS.length; i++) {
            if (in(e.x(), e.y(), px + 10, py + 46 + i * 30, 108, 26)) { final int idx = i; later = () -> { tab = idx; click(); init(); }; return true; }
        }
        for (Row r : new ArrayList<>(rows)) {
            if (in(e.x(), e.y(), r.x, r.y, r.w, r.h)) { later = () -> { click(); r.act.run(); }; return true; }
        }
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float dt) {
        long now = System.currentTimeMillis();
        g.fillGradient(0, 0, width, height, 0xF0090620, 0xF0000000);
        Fx.aurora(g, width, height, now);
        Fx.sparkles(g, 0, 0, width, height, 70, now);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        super.extractRenderState(g, mx, my, dt);
        long now = System.currentTimeMillis();

        // panel
        g.fill(px - 6, py - 6, px + PW + 6, py + PH + 6, 0x40000000);
        Fx.rainbowBorder(g, px, py, PW, PH, 2, now);
        g.fillGradient(px, py, px + PW, py + PH, 0xF01C1236, 0xF00A0618);
        Fx.sheen(g, px, py, PW, PH, now);
        g.fill(px + 122, py + 40, px + 123, py + PH - 26, 0x44FFFFFF);

        // title
        Rainbow.draw(g, font, "UTILITIES DSMP", px + 14, py + 10, 2f);
        g.text(font, "Esc to close", px + PW - 66, py + 14, 0xFF777788, true);
        g.fill(px + 10, py + 33, px + PW - 10, py + 34, 0x33FFFFFF);

        // tabs
        for (int i = 0; i < TABS.length; i++) {
            int x = px + 10, y = py + 46 + i * 30;
            boolean sel = i == tab, hov = in(mx, my, x, y, 108, 26);
            g.fillGradient(x, y, x + 108, y + 26, sel ? 0xFF3A2A66 : hov ? 0xFF2A2050 : 0xFF181030, sel ? 0xFF251A48 : 0xFF120C26);
            if (sel) g.fill(x, y, x + 3, y + 26, Rainbow.at(i * 6));
            if (hov || sel) Fx.rainbowBorder(g, x, y, 108, 26, 1, now);
            g.item(new net.minecraft.world.item.ItemStack(ICONS[i]), x + 6, y + 5);
            g.text(font, TABS[i], x + 28, y + 9, sel ? 0xFFFFFFFF : 0xFFBBBBCC, true);
        }

        // rows
        String hover = "";
        for (Row r : rows) {
            boolean hov = in(mx, my, r.x, r.y, r.w, r.h);
            if (hov) hover = r.desc;
            g.fillGradient(r.x, r.y, r.x + r.w, r.y + r.h, hov ? 0xFF33285E : 0xFF221846, hov ? 0xFF281E4C : 0xFF181034);
            if (hov) Fx.rainbowBorder(g, r.x, r.y, r.w, r.h, 1, now);
            if (r.on != null) {
                g.text(font, r.label, r.x + 8, r.y + 7, 0xFFFFFFFF, true);
                boolean on = r.on.getAsBoolean();
                float cur = knob.getOrDefault(r.label, on ? 1f : 0f);
                cur += ((on ? 1f : 0f) - cur) * 0.25f;
                knob.put(r.label, cur);
                int tx = r.x + r.w - 44, ty = r.y + 4;
                g.fill(tx, ty, tx + 34, ty + 14, on ? 0xFF2E9E4F : 0xFF7A2E3A);
                int kx = tx + 2 + (int) (cur * 20);
                g.fill(kx, ty + 2, kx + 10, ty + 12, 0xFFFFFFFF);
            } else {
                g.centeredText(font, r.label, r.x + r.w / 2, r.y + 7, 0xFFFFFFFF);
            }
        }

        // description bar
        if (!hover.isEmpty()) g.text(font, hover, px + 128, py + PH - 17, 0xFFAAAAC8, true);

        // open animation: fade in from black
        long age = now - opened;
        if (age < 300) g.fill(0, 0, width, height, ((int) (200 * (1 - age / 300.0)) << 24));
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
