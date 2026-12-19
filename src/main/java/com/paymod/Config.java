package com.paymod;

import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class Config {
    public static final class Data {
        public boolean toasts = true, toastSound = true, textsVisible = true, payIcon = true;
        public boolean payButtons = true, confirmPay = true;
        public boolean claudityOn = true, petVisible = true, petReacts = true, petFollows = true;
        public boolean convoMode = true, wakeWord = true, chatEcho = true, allowAnyCommand = false, farmWatch = false;
        public boolean voiceOut = true, micOn = true, debug = false;
        public long minToast = 1_000_000L;
        public String apiKey = "";
        public String model = "claude-opus-5-5";
        public String voice = "en-US-AndrewNeural";
        public String webVoice = "Brian";
        public int voiceRate = 8;
    }

    private static final Gson GSON = new Gson();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("utilities_dsmp_config.json");
    public static Data d = new Data();

    private Config() {}

    public static void load() {
        try {
            Path old = FabricLoader.getInstance().getConfigDir().resolve("paymod_config.json");
            Path use = Files.exists(FILE) ? FILE : old;     // keep settings from older versions
            if (Files.exists(use)) {
                Data x = GSON.fromJson(Files.readString(use), Data.class);
                if (x != null) d = x;
            }
        } catch (Exception ignored) {}
    }

    public static void save() {
        try { Files.writeString(FILE, GSON.toJson(d)); } catch (Exception ignored) {}
    }
}
