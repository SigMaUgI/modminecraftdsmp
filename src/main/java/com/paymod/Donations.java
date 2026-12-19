package com.paymod;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;

public final class Donations {
    /** Matches "Steve paid you $1.5M", "Steve paid you 2,000,000", "Steve paid you 500k". */
    private static final Pattern P = Pattern.compile(
        "([A-Za-z0-9_]{3,16}) paid you \\$?([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([kKmMbB])?");
    private static final Gson GSON = new Gson();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("paymod_totals.json");
    private static Map<String, Long> totals = new HashMap<>();

    private Donations() {}

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                Map<String, Long> m = GSON.fromJson(Files.readString(FILE), new TypeToken<Map<String, Long>>() {}.getType());
                if (m != null) totals = m;
            }
        } catch (Exception ignored) {}
    }

    private static void save() {
        try { Files.writeString(FILE, GSON.toJson(totals)); } catch (Exception ignored) {}
    }

    public static void onMessage(String raw) {
        Matcher m = P.matcher(raw);
        if (!m.find()) return;
        try {
            double n = Double.parseDouble(m.group(2).replace(",", ""));
            String s = m.group(3);
            double mult = s == null ? 1 : switch (s.toLowerCase()) {
                case "k" -> 1e3; case "m" -> 1e6; case "b" -> 1e9; default -> 1;
            };
            handle(m.group(1), (long) (n * mult));
        } catch (NumberFormatException ignored) {}
    }

    public static void handle(String user, long amount) {
        totals.merge(user, amount, Long::sum);
        save();
        Heads.remember(user);
        if (amount >= 1_000_000L) Toasts.add(user, amount);
        if (amount >= 24_000_000L && amount <= 26_000_000L) JumpGame.start();
    }

    public static List<Map.Entry<String, Long>> top(int n) {
        return totals.entrySet().stream()
            .sorted((a, b) -> Long.compare(b.getValue(), a.getValue()))
            .limit(n).map(e -> Map.entry(e.getKey(), e.getValue())).toList();
    }

    public static String fmt(long v) {
        if (v >= 1_000_000_000L) return trim(v / 1e9) + "B";
        if (v >= 1_000_000L) return trim(v / 1e6) + "M";
        if (v >= 1_000L) return trim(v / 1e3) + "K";
        return String.valueOf(v);
    }

    private static String trim(double d) {
        String s = String.format(Locale.ROOT, "%.2f", d);
        s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s;
    }
}
