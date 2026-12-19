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
    /**
     * ONLY a server message that STARTS with the username counts:
     * "J0cab paid you $ 1", "Steve paid you $1.5M", "Steve paid you 500k".
     * A player typing it in chat ("<Striker> ohio sigma paid you 500t") does NOT match,
     * because the line starts with "<Striker>" and the name must be the very first word.
     */
    private static final Pattern P = Pattern.compile(
        "^[\\s\\p{Cf}]*([A-Za-z0-9_.*]{3,20}) paid you\\s*[^A-Za-z0-9\\s]{0,3}\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([kKmMbB])?(?![A-Za-z0-9])");
    private static final Pattern AMT = Pattern.compile("^\\$?([0-9][0-9,]*(?:\\.[0-9]+)?)([kKmMbB]?)$");
    private static final Gson GSON = new Gson();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("paymod_totals.json");
    private static Map<String, Long> totals = new HashMap<>();

    public record Pay(String user, long amount) {}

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

    private static long mult(String suffix) {
        if (suffix == null || suffix.isEmpty()) return 1;
        return switch (suffix.toLowerCase()) { case "k" -> 1_000L; case "m" -> 1_000_000L; case "b" -> 1_000_000_000L; default -> 1L; };
    }

    /** Returns the payment in a chat line, or null. */
    public static Pay match(String raw) {
        Matcher m = P.matcher(raw);
        if (!m.find()) return null;
        if (raw.trim().startsWith("<")) return null;
        try {
            double n = Double.parseDouble(m.group(2).replace(",", ""));
            return new Pay(m.group(1), (long) (n * mult(m.group(3))));
        } catch (NumberFormatException e) { return null; }
    }

    /** "2m", "1.5k", "1,000,000" -> number, or -1 if it can't be understood. */
    public static long parseAmount(String s) {
        Matcher m = AMT.matcher(s.trim());
        if (!m.matches()) return -1;
        try { return (long) (Double.parseDouble(m.group(1).replace(",", "")) * mult(m.group(2))); }
        catch (NumberFormatException e) { return -1; }
    }

    public static void onMessage(String raw) {
        Pay p = match(raw);
        if (p != null) handle(p.user(), p.amount());
    }

    public static void handle(String user, long amount) {
        totals.merge(user, amount, Long::sum);
        save();
        Heads.remember(user);
        if (Config.d.toasts && amount >= Config.d.minToast) Toasts.add(user, amount);
        if (amount >= 24_000_000L && amount <= 26_000_000L) PayGames.offer("jump", user, amount, false);
        else if (amount >= 49_000_000L && amount <= 51_000_000L) PayGames.offer("giveaway", user, amount, false);
        else if (amount >= 99_000_000L && amount <= 101_000_000L) PayGames.offer("build", user, amount, false);
        else if (amount >= 249_000_000L && amount <= 251_000_000L) TpActions.offerTpAuto();
        else if (amount >= 499_000_000L && amount <= 501_000_000L) TpActions.offerTpa(user);
        Pet.react(user, amount);
    }

    public static void resetTotals() { totals.clear(); save(); }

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
        return s.replaceAll("0+$", "").replaceAll("\\.$", "");
    }
}
