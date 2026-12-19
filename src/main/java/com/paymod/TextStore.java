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

/** Rainbow texts placed on the screen. Positions are the CENTER of the text, stored as fractions of the screen. */
public final class TextStore {
    public static final class Placed {
        public List<String> lines = new ArrayList<>();
        public float fx, fy;
    }

    private static final Gson GSON = new Gson();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("utilities_dsmp_texts.json");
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
        try {
            Files.createDirectories(FILE.getParent());
            Path tmp = FILE.resolveSibling(FILE.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(texts));
            Files.move(tmp, FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            Dbg.chat("§c[Utilities] Couldn't save your texts: " + e.getMessage());
        }
    }

    /** Called when you join a world: makes sure your saved texts are loaded. */
    public static void reloadIfEmpty() {
        if (texts.isEmpty()) load();
    }

    public static int count() { return texts.size(); }

    public static void add(List<String> lines, float fx, float fy) {
        Placed p = new Placed();
        p.lines = new ArrayList<>(lines);
        p.fx = fx;
        p.fy = fy;
        texts.add(p);
        save();
    }

    /** Scale used for texts on the screen. */
    public static final float SCALE = 1.6f;

    public static int widthOf(Font f, List<String> lines) {
        int w = 0;
        for (String l : lines) w = Math.max(w, f.width(l));
        return w;
    }

    /**
     * Rainbow text, every line CENTERED around cx. y is the top of the first line.
     * The colours flow smoothly through the letters, with a soft shadow.
     */
    public static void drawLines(GuiGraphicsExtractor g, List<String> lines, int cx, int y, float scale) {
        Font f = Minecraft.getInstance().font;
        int idx = 0;
        g.pose().pushMatrix();
        g.pose().translate(cx, y);
        g.pose().scale(scale, scale);
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            int x = -f.width(line) / 2;
            for (int k = 0; k < line.length(); k++) {
                String c = String.valueOf(line.charAt(k));
                g.text(f, c, x, i * 11, Rainbow.at(idx++), true);
                x += f.width(c);
            }
        }
        g.pose().popMatrix();
    }

    public static void clearAll() { texts.clear(); save(); }

    public static void render(GuiGraphicsExtractor g) {
        if (!Config.d.textsVisible) return;
        int W = g.guiWidth(), H = g.guiHeight();
        for (Placed p : texts) drawLines(g, p.lines, (int) (p.fx * W), (int) (p.fy * H), SCALE);
    }

    /** Deletes the top-most text under the given GUI coordinates. */
    public static boolean removeAt(double mx, double my) {
        Minecraft mc = Minecraft.getInstance();
        int W = mc.getWindow().getGuiScaledWidth(), H = mc.getWindow().getGuiScaledHeight();
        for (int i = texts.size() - 1; i >= 0; i--) {
            Placed p = texts.get(i);
            int x = (int) (p.fx * W), y = (int) (p.fy * H);
            float w = widthOf(mc.font, p.lines) * SCALE, h = p.lines.size() * 11 * SCALE;
            if (mx >= x - w / 2 - 3 && mx <= x + w / 2 + 3 && my >= y - 3 && my <= y + h + 3) {
                texts.remove(i);
                save();
                return true;
            }
        }
        return false;
    }
}
