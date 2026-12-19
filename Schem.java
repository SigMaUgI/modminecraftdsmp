package com.paymod;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.GZIPOutputStream;
import net.minecraft.client.Minecraft;

/** Writes a Sponge v2 .schem (WorldEdit / FAWE / Axiom / Litematica can load it) into <game folder>/schematics. */
public final class Schem {
    private Schem() {}

    public static String write(String name, JsonObject palette, JsonArray layers) throws IOException {
        int h = layers.size();
        if (h < 1 || h > 96) return "ERROR: layers must have 1-96 levels";
        int len = 0, wid = 0;
        for (int y = 0; y < h; y++) {
            JsonArray rows = layers.get(y).getAsJsonArray();
            len = Math.max(len, rows.size());
            for (int z = 0; z < rows.size(); z++) wid = Math.max(wid, rows.get(z).getAsString().length());
        }
        if (len < 1 || wid < 1 || len > 128 || wid > 128) return "ERROR: size must be within 128x128";

        Map<String, Integer> idx = new LinkedHashMap<>();
        idx.put("minecraft:air", 0);
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        for (int y = 0; y < h; y++) {
            JsonArray rows = layers.get(y).getAsJsonArray();
            for (int z = 0; z < len; z++) {
                String row = z < rows.size() ? rows.get(z).getAsString() : "";
                for (int x = 0; x < wid; x++) {
                    char c = x < row.length() ? row.charAt(x) : ' ';
                    String id = "minecraft:air";
                    if (c != ' ' && c != '.') {
                        if (!palette.has(String.valueOf(c))) return "ERROR: character '" + c + "' is not in the palette";
                        id = palette.get(String.valueOf(c)).getAsString();
                        if (!id.contains(":")) id = "minecraft:" + id;
                    }
                    int pi = idx.computeIfAbsent(id, k -> idx.size());
                    while ((pi & ~0x7F) != 0) { data.write((pi & 0x7F) | 0x80); pi >>>= 7; }
                    data.write(pi);
                }
            }
        }

        File dir = new File(Minecraft.getInstance().gameDirectory, "schematics");
        dir.mkdirs();
        String safe = name.replaceAll("[^A-Za-z0-9_-]", "_");
        if (safe.isEmpty()) safe = "claudity_build";
        File out = new File(dir, safe + ".schem");

        try (DataOutputStream o = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(out.toPath())))) {
            o.writeByte(10); o.writeUTF("Schematic");
            intTag(o, "Version", 2);
            intTag(o, "DataVersion", 3955);
            shortTag(o, "Width", wid);
            shortTag(o, "Height", h);
            shortTag(o, "Length", len);
            intTag(o, "PaletteMax", idx.size());
            o.writeByte(10); o.writeUTF("Palette");
            for (var e : idx.entrySet()) intTag(o, e.getKey(), e.getValue());
            o.writeByte(0);
            byte[] bd = data.toByteArray();
            o.writeByte(7); o.writeUTF("BlockData"); o.writeInt(bd.length); o.write(bd);
            o.writeByte(11); o.writeUTF("Offset"); o.writeInt(3); o.writeInt(0); o.writeInt(0); o.writeInt(0);
            o.writeByte(0);
        }
        return "Saved " + wid + "x" + h + "x" + len + " (W x H x L) to " + out.getAbsolutePath();
    }

    private static void intTag(DataOutputStream o, String n, int v) throws IOException { o.writeByte(3); o.writeUTF(n); o.writeInt(v); }
    private static void shortTag(DataOutputStream o, String n, int v) throws IOException { o.writeByte(2); o.writeUTF(n); o.writeShort(v); }
}
