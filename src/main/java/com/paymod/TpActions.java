package com.paymod;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayDeque;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * $250M  -> runs /tpauto
 * $500M  -> asks you: Accept (/tpa name) / Later (copies "/tpa name") / No
 * If a minigame is running they wait until it's over.
 */
public final class TpActions {
    private static final ArrayDeque<String> tpaQueue = new ArrayDeque<>();
    private static int autoWaiting = 0;
    private static long nextAt = 0;

    private TpActions() {}

    public static void offerTpa(String user) { if (Config.d.payIcon) tpaQueue.add(user); }

    public static void offerTpAuto() { if (Config.d.payIcon) autoWaiting++; }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.getConnection() == null) return;
        if (PayGames.busy() || System.currentTimeMillis() < nextAt) return;
        if (autoWaiting > 0) {
            autoWaiting--;
            ConfirmPayScreen.send("tpauto");
            Dbg.chat("Sent /tpauto");
            nextAt = System.currentTimeMillis() + 1500;
            return;
        }
        if (!tpaQueue.isEmpty() && mc.gui.screen() == null) {
            String u = tpaQueue.poll();
            mc.gui.setScreen(new TpaScreen(u));
        }
    }

    /** Icon for the top-left list: $250M = /tpauto, $500M = /tpa window. */
    public static void drawIcon(GuiGraphicsExtractor g, int x, int y, boolean tpa) {
        Font f = Minecraft.getInstance().font;
        long now = System.currentTimeMillis();
        int w = 156, h = 44, border = tpa ? 0xFF55DDFF : 0xFFFF9BD2;
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, border);
        g.fillGradient(x, y, x + w, y + h, 0xE0201838, 0xE00A0614);
        g.fill(x, y, x + w, y + 1, 0x40FFFFFF);
        int bob = (int) (Math.sin(now / 300.0) * 2);
        g.item(new ItemStack(Items.ENDER_PEARL), x + 10, y + 14 + bob);
        Fx.sparkles(g, x + 4, y + 4, 32, 36, 4, now);
        Money.text(g, f, tpa ? "$500M" : "$250M", x + 40, y + 5, 1.3f, Money.GREEN);
        g.text(f, tpa ? "= TELEPORT (/tpa)" : "= /tpauto", x + 40, y + 19, 0xFFFFFFFF, true);
        g.text(f, tpa ? "Accept / Later / No" : "auto teleport on", x + 40, y + 31, border, true);
    }

    public static void copy(String text) {
        Minecraft mc = Minecraft.getInstance();
        try {
            Object kh = mc.keyboardHandler;
            kh.getClass().getMethod("setClipboard", String.class).invoke(kh, text);
            return;
        } catch (Throwable ignored) {}
        try {
            Object win = Minecraft.class.getMethod("getWindow").invoke(mc);
            long handle = 0;
            for (String n : new String[] {"handle", "getWindow"}) {
                try { handle = (long) win.getClass().getMethod(n).invoke(win); break; } catch (Throwable ignored) {}
            }
            Class.forName("org.lwjgl.glfw.GLFW").getMethod("glfwSetClipboardString", long.class, CharSequence.class).invoke(null, handle, text);
            return;
        } catch (Throwable ignored) {}
        try {
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(text), null);
        } catch (Throwable ignored) {}
    }
}
