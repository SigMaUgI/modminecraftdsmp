package com.paymod;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Rainbow texts placed on the screen. Positions are stored as fractions of the screen. */
public final class TextStore {
    public static final class Placed {
        public List<String> lines = new ArrayList<>();
        public float fx, fy;
    }

    private static final Gson GSON = new Gson();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("paymod_texts.json");
    private static List<Placed> texts = new ArrayList<>();

    private TextStore() {}

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                List<Placed> l = GSON.fromJson(Files.readString(FILE), new TypeToken<List<Placed>>() {}.getType());
                if (l != null) texts = l;
            }
        } catch (Exception ignored) {}
    }

    private static void save() {
        try { Files.writeString(FILE, GSON.toJson(texts)); } catch (Exception ignored) {}
    }

    public static void add(List<String> lines, float fx, float fy) {
        Placed p = new Placed();
        p.lines = new ArrayList<>(lines);
        p.fx = fx;
        p.fy = fy;
        texts.add(p);
        save();
    }

    public static void drawLines(GuiGraphicsExtractor g, List<String> lines, int x, int y) {
        Font f = Minecraft.getInstance().font;
        int idx = 0;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            int cx = x;
            for (int k = 0; k < line.length(); k++) {
                String c = String.valueOf(line.charAt(k));
                g.text(f, c, cx, y + i * 10, Rainbow.at(idx++), true);
                cx += f.width(c);
            }
        }
    }

    public static void clearAll() { texts.clear(); save(); }

    public static void render(GuiGraphicsExtractor g) {
        if (!Config.d.textsVisible) return;
        int W = g.guiWidth(), H = g.guiHeight();
        for (Placed p : texts) drawLines(g, p.lines, (int) (p.fx * W), (int) (p.fy * H));
    }

    /** Deletes the top-most text under the given GUI coordinates. */
    public static boolean removeAt(double mx, double my) {
        Minecraft mc = Minecraft.getInstance();
        int W = mc.getWindow().getGuiScaledWidth(), H = mc.getWindow().getGuiScaledHeight();
        for (int i = texts.size() - 1; i >= 0; i--) {
            Placed p = texts.get(i);
            int x = (int) (p.fx * W), y = (int) (p.fy * H);
            int w = 0;
            for (String l : p.lines) w = Math.max(w, mc.font.width(l));
            int h = p.lines.size() * 10;
            if (mx >= x - 2 && mx <= x + w + 2 && my >= y - 2 && my <= y + h + 2) {
                texts.remove(i);
                save();
                return true;
            }
        }
        return false;
    }
}
