package com.paymod;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Tiny helper: shows errors in your chat so problems can be reported instead of failing silently. */
public final class Dbg {
    private Dbg() {}

    public static void chat(String s) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> { if (mc.player != null) mc.player.sendSystemMessage(Component.literal(s)); });
    }

    public static void log(String s) {
        if (Config.d.debug) chat("§8[Utilities debug] " + s);
    }

    public static void err(String where, Throwable t) {
        t.printStackTrace();
        chat("§c[Utilities] problem in " + where + ": " + t.getClass().getSimpleName() + " " + t.getMessage());
    }
}
