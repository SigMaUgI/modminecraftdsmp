package com.paymod;

import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Items;

/** Press J. Animated rainbow menu with categories on the left and switches on the right. */
public class MenuScreen extends Screen {
    private record Row(int x, int y, int w, int h, String label, Runnable act, BooleanSupplier on, String desc) {}

    private static final String[] TABS = {"Donations", "Texts", "Pay Games", "Giveaways", "Settings"};
    private static final net.minecraft.world.item.Item[] ICONS =
        {Items.GOLD_INGOT, Items.NAME_TAG, Items.RABBIT_FOOT, Items.NETHER_STAR, Items.COMPARATOR};
    private static final long[] MINS = {100_000L, 1_000_000L, 5_000_000L, 10_000_000L, 25_000_000L};
    private static int tab = 0;
    private static boolean resetArmed;
    private static String gPrize = "50m", gWinners = "5", gTime = "2m";
    private static int gKey = -1;
    private int skip;                                  // rows already used by input boxes
    private final EditBox[] gBoxes = new EditBox[3];
    private final List<int[]> labelPos = new ArrayList<>();
    private final List<String> labelText = new ArrayList<>();

    /** Opens the menu on a given tab (used by /giveaway). */
    public static void showTab(int t) { tab = t; }

    private void syncBoxes() {
        if (gBoxes[0] != null) gPrize = gBoxes[0].getValue();
        if (gBoxes[1] != null) gWinners = gBoxes[1].getValue();
        if (gBoxes[2] != null) gTime = gBoxes[2].getValue();
    }

    private EditBox input(int row, String label, String value, String hint) {
        int y = py + 46 + row * 23;
        labelPos.add(new int[] {px + 132, y + 6});
        labelText.add(label);
        EditBox b = new EditBox(font, px + 232, y, PW - 246, 20, Component.literal(label));
        b.setMaxLength(12);
        b.setValue(value);
        b.setHint(Component.literal(hint));
        addRenderableWidget(b);
        return b;
    }
    private static final int PW = 420, PH = 285;

    private final List<Row> rows = new ArrayList<>();
    private final Map<String, Float> knob = new HashMap<>();
    private final long opened = System.currentTimeMillis();
    private int px, py;
    private Runnable later;   // click actions run on the next tick so the widget list is never changed mid-click

    public MenuScreen() { super(Component.literal("Utilities Dsmp")); resetArmed = false; }

    @Override
    protected void init() {
        clearWidgets();
        rows.clear();
        labelPos.clear();
        labelText.clear();
        skip = 0;
        gBoxes[0] = gBoxes[1] = gBoxes[2] = null;
        px = width / 2 - PW / 2;
        py = height / 2 - PH / 2;
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            addWidget(Button.builder(Component.literal(TABS[i]), b -> later = () -> { syncBoxes(); resetArmed = false; tab = idx; click(); init(); })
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
                toggle("Pay games on", () -> Config.d.payIcon, v -> Config.d.payIcon = v, "$25M jumping jacks, $50M giveaway, $100M bedrock box, $250M /tpauto, $500M /tpa menu. Games queue up if you get paid mid-game");
                button("Test: jumping jacks ($25M)", () -> { Minecraft.getInstance().gui.setScreen(null); PayGames.offer("jump", "Test", 25_000_000L, true); }, "Try it without a payment");
                button("Test: giveaway ($50M)", () -> { Minecraft.getInstance().gui.setScreen(null); PayGames.offer("giveaway", "Test", 50_000_000L, true); }, "5 winners, 2 minutes to join");
                button("Test: build box ($100M)", () -> { Minecraft.getInstance().gui.setScreen(null); PayGames.offer("build", "Test", 100_000_000L, true); }, "Client-side only: the server does not see it. Walk, jump and place amethyst inside a 10x10x20 bedrock box");
                button("Test: /tpauto ($250M) - sends it", () -> { Minecraft.getInstance().gui.setScreen(null); TpActions.offerTpAuto(); }, "Really runs /tpauto, same as getting paid $250M");
                button("Test: /tpa menu ($500M)", () -> { Minecraft.getInstance().gui.setScreen(null); TpActions.offerTpa("Test"); }, "Opens the Accept / Later / No window");
                button("Stop everything and clear the line", PayGames::stopAll, "Ends the game, brings you back and unlocks your camera");
            }
            case 3 -> {
                gBoxes[0] = input(0, "Total prize", gPrize, "e.g. 50m");
                gBoxes[1] = input(1, "Winners", gWinners, "e.g. 5");
                gBoxes[2] = input(2, "Time to join", gTime, "e.g. 2m or 90s");
                skip = 4;
                if (!Giveaway.active()) {
                    button("START GIVEAWAY", () -> {
                        syncBoxes();
                        String err = Giveaway.startFromMenu(gPrize, gWinners, gTime);
                        if (err != null) Dbg.chat("§c[Giveaway] " + err);
                        else Minecraft.getInstance().gui.setScreen(null);
                        init();
                    }, "People whisper you !join to enter. A timer banner shows at the top of the screen");
                } else {
                    if (Giveaway.paused()) {
                        button("Pay pending winner", () -> { Giveaway.retryPay(); Minecraft.getInstance().gui.setScreen(null); }, "Opens the pay confirmation again");
                        button("Skip this winner", () -> { Giveaway.skipWinner(); init(); }, "Moves on to the next winner without paying");
                    }
                    button("Cancel giveaway", () -> { Giveaway.cancel(); init(); }, "Stops it. Nobody gets paid");
                }
            }
            default -> {
                toggle("Claudity (off = removed completely)", () -> Config.d.claudityOn, v -> {
                    Config.d.claudityOn = v;
                    Config.d.petVisible = v;
                    if (!v) { Voice.shutUp(); Voice.stopMic(); }
                    else if (Config.d.micOn) Voice.startMic();
                }, "Off = no pet, no voice, no microphone, nothing. On = he comes back");
                toggle("Debug messages in chat", () -> Config.d.debug, v -> Config.d.debug = v, "Prints what the mod is doing so problems can be found");
                toggle("Confirm every /pay", () -> Config.d.confirmPay, v -> Config.d.confirmPay = v, "Opens the 'are you sure?' window before any /pay is sent");
                button(resetArmed ? "CLICK AGAIN to reset Top Donators" : "Reset Top Donators (/topdonate)", () -> {
                    if (resetArmed) {
                        Donations.resetTotals();
                        resetArmed = false;
                        Dbg.chat("§a[Utilities] Top donators reset. The podium is empty now.");
                    } else {
                        resetArmed = true;
                    }
                    init();
                }, "Wipes the /topdonate podium. Click twice so you can't do it by accident");
                button("Close menu", this::onClose, "");
            }
        }
    }

    private void add(String label, Runnable act, BooleanSupplier on, String desc) {
        int i = rows.size() + skip;
        Row r = new Row(px + 128, py + 46 + i * 23, PW - 142, 20, label, act, on, desc);
        rows.add(r);
        addWidget(Button.builder(Component.literal(label), b -> later = () -> { click(); Dbg.log("menu: " + label); act.run(); })
            .bounds(r.x, r.y, r.w, r.h).build());
    }

    @Override
    public void tick() {
        super.tick();
        if (tab == 3 && Giveaway.key() != gKey) { gKey = Giveaway.key(); syncBoxes(); init(); }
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

    private static long lastClick;

    /** One click sound, never more than one every 150 ms. */
    private void click() {
        long now = System.currentTimeMillis();
        if (now - lastClick < 150) return;
        lastClick = now;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (super.mouseClicked(e, dbl)) return true;
        if (e.button() != 0) return false;
        for (int i = 0; i < TABS.length; i++) {
            if (in(e.x(), e.y(), px + 10, py + 46 + i * 30, 108, 26)) { final int idx = i; later = () -> { syncBoxes(); resetArmed = false; tab = idx; click(); init(); }; return true; }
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

        // giveaway tab: labels for the input boxes and a live preview
        for (int i = 0; i < labelText.size(); i++) g.text(font, labelText.get(i), labelPos.get(i)[0], labelPos.get(i)[1], 0xFFCFCFE8, true);
        if (tab == 3 && gBoxes[0] != null) {
            long p = Donations.parseAmount(gBoxes[0].getValue().trim());
            int w = 0;
            try { w = Integer.parseInt(gBoxes[1].getValue().trim()); } catch (Exception ignored) {}
            int sec = Giveaway.parseSeconds(gBoxes[2].getValue());
            String pv = (p > 0 && w > 0 && sec > 0)
                ? "Each winner gets $" + Donations.fmt(p / w) + "   |   joining lasts " + (sec / 60) + "m " + (sec % 60) + "s"
                : "Fill in the prize, winners and time";
            Money.text(g, font, pv, px + 132, py + 46 + 3 * 23 + 6, 1f, 0xFFFFE066);
            g.text(font, Giveaway.status(), px + 132, py + PH - 30, 0xFF9CE8B0, true);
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
