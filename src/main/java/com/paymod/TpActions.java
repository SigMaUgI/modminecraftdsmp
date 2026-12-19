package com.paymod;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayDeque;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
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
