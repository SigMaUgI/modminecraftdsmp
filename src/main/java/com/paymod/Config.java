package com.paymod;

import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class Config {
    public static final class Data {
        public boolean toasts = true, toastSound = true, textsVisible = true, payIcon = false;
        public boolean petReacts = true;
        public boolean voiceOut = true, micOn = false, wakeWord = true;
        public int ttsRate = 1;
        public String ttsVoice = "";
        public boolean confirmPay = true, payButtons = true, farmWatch = false;
        public boolean claudityOn = true, petVisible = true, convoMode = false, allowAnyCommand = false, chatEcho = true;
        public long minToast = 1_000_000L;
        public String apiKey = "";
        public String model = "claude-opus-5-5";
    }

    private static final Gson GSON = new Gson();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("paymod_config.json");
    public static Data d = new Data();

    private Config() {}

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                Data x = GSON.fromJson(Files.readString(FILE), Data.class);
                if (x != null) d = x;
            }
        } catch (Exception ignored) {}
    }

    public static void save() {
        try { Files.writeString(FILE, GSON.toJson(d)); } catch (Exception ignored) {}
    }
}
