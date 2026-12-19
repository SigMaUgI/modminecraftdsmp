package com.paymod;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.util.UUIDUtil;
import net.minecraft.world.entity.player.PlayerSkin;

public final class Heads {
    private static final Map<String, PlayerSkin> CACHE = new HashMap<>();

    private Heads() {}

    /** Remember skins of players we can currently see, so heads still work after they log off. */
    public static void remember(String name) {
        var conn = Minecraft.getInstance().getConnection();
        if (conn == null) return;
        var info = conn.getPlayerInfo(name);
        if (info != null) CACHE.put(name.toLowerCase(), info.getSkin());
    }

    public static void draw(GuiGraphics g, String name, int x, int y, int size) {
        PlayerSkin skin = CACHE.get(name.toLowerCase());
        if (skin == null) {
            remember(name);
            skin = CACHE.get(name.toLowerCase());
        }
        if (skin == null) skin = DefaultPlayerSkin.get(UUIDUtil.createOfflinePlayerUUID(name));
        PlayerFaceRenderer.draw(g, skin, x, y, size);
    }
}
