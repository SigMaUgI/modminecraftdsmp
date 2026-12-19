package com.paymod;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Claudity's voice. Talking uses the computer's built-in speech (Windows / macOS / Linux).
 * Hearing uses Windows' built-in speech recognition (Windows only), which runs on your PC.
 * Only text that starts with "hey claude" (or is spoken while you hold the talk key) is ever sent to the AI.
 */
public final class Voice {
    private static final String OS = System.getProperty("os.name", "").toLowerCase();
    private static final boolean WIN = OS.contains("win"), MAC = OS.contains("mac");
    private static final Pattern WAKE = Pattern.compile(
        "(?i)^\\s*(hey|hay|hi|hello|ok|okay)[ ,]+(claude|clawed|cloud|clod|claud|clawd|claudity)\\b[\\s,.!?:-]*");
    private static final Pattern MONEY = Pattern.compile("\\$([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([kKmMbB])?");

    private static Process tts, stt;
    private static volatile boolean speaking, micUp;
    private static volatile long speakEnd, pttUntil;

    private Voice() {}

    public static boolean isSpeaking() { return speaking; }
    public static boolean micRunning() { return micUp; }
    public static boolean pttActive() { return System.currentTimeMillis() <= pttUntil; }

    /** Called every client tick with whether the talk key is held. */
    public static void tick(boolean talkKeyDown) {
        if (talkKeyDown) pttUntil = System.currentTimeMillis() + 1800;
    }

    // ------------------------------------------------------------------ talking

    private static String ps(String script) {
        return Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
    }

    private static String cleanForSpeech(String t) {
        String s = t.replaceAll("[*_`#>~]", "").replaceAll("[\\p{So}\\p{Cn}]", "");
        Matcher m = MONEY.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String suf = m.group(2) == null ? "" : switch (m.group(2).toLowerCase()) {
                case "k" -> " thousand"; case "m" -> " million"; case "b" -> " billion"; default -> "";
            };
            m.appendReplacement(sb, Matcher.quoteReplacement(m.group(1) + suf + " dollars"));
        }
        m.appendTail(sb);
        return sb.toString().trim();
    }

    public static synchronized void speak(String text, String mood) {
        if (!Config.d.voiceOut) return;
        String clean = cleanForSpeech(text);
        if (clean.isEmpty()) return;
        int rate = Config.d.ttsRate + switch (mood == null ? "" : mood) {
            case "sad" -> -2; case "angry" -> 2; case "laughing", "happy" -> 1; case "smug" -> -1; default -> 0;
        };
        rate = Math.max(-10, Math.min(10, rate));
        if (tts != null && tts.isAlive()) tts.destroyForcibly();
        final int r = rate;
        Thread t = new Thread(() -> {
            try {
                ProcessBuilder pb;
                if (WIN) {
                    pb = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", ps(
                        "Add-Type -AssemblyName System.Speech; $s=New-Object System.Speech.Synthesis.SpeechSynthesizer; "
                        + "if($env:CLAUDITY_VOICE){ try{$s.SelectVoice($env:CLAUDITY_VOICE)}catch{} }; "
                        + "$s.Rate=[int]$env:CLAUDITY_RATE; $s.Volume=100; $s.Speak($env:CLAUDITY_TEXT)"));
                    pb.environment().put("CLAUDITY_TEXT", clean);
                    pb.environment().put("CLAUDITY_RATE", String.valueOf(r));
                    pb.environment().put("CLAUDITY_VOICE", Config.d.ttsVoice == null ? "" : Config.d.ttsVoice);
                } else if (MAC) {
                    pb = new ProcessBuilder("say", "-r", String.valueOf(175 + r * 12), clean);
                } else {
                    pb = new ProcessBuilder("sh", "-c", "spd-say -w \"$CLAUDITY_TEXT\" || espeak \"$CLAUDITY_TEXT\"");
                    pb.environment().put("CLAUDITY_TEXT", clean);
                }
                pb.redirectErrorStream(true);
                Process p = pb.start();
                synchronized (Voice.class) { tts = p; }
                speaking = true;
                p.getInputStream().transferTo(java.io.OutputStream.nullOutputStream());
                p.waitFor();
            } catch (Exception ignored) {
            } finally {
                speakEnd = System.currentTimeMillis();
                speaking = false;
            }
        }, "claudity-tts");
        t.setDaemon(true);
        t.start();
    }

    /** Lists installed Windows voices (for /claudity voices). */
    public static void listVoices(Consumer<String> out) {
        if (!WIN) { out.accept("Voice list is Windows only. Your system uses its default voice."); return; }
        Thread t = new Thread(() -> {
            try {
                Process p = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", ps(
                    "Add-Type -AssemblyName System.Speech; (New-Object System.Speech.Synthesis.SpeechSynthesizer).GetInstalledVoices() | ForEach-Object { $_.VoiceInfo.Name }"))
                    .redirectErrorStream(true).start();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) if (!line.isBlank()) out.accept(line.trim());
                }
            } catch (Exception e) { out.accept("Could not list voices: " + e.getMessage()); }
        }, "claudity-voices");
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------------ hearing

    public static synchronized void startMic() {
        if (stt != null && stt.isAlive()) return;
        if (!WIN) { Pet.say("Hearing you only works on Windows for now. I can still talk, though.", "sad"); return; }
        try {
            String script =
                "[Console]::OutputEncoding=[Text.Encoding]::UTF8; "
                + "try { Add-Type -AssemblyName System.Speech; "
                + "$e=New-Object System.Speech.Recognition.SpeechRecognitionEngine; $e.SetInputToDefaultAudioDevice(); "
                + "$e.LoadGrammar((New-Object System.Speech.Recognition.DictationGrammar)); "
                + "[Console]::Out.WriteLine('__READY__'); [Console]::Out.Flush(); "
                + "while($true){ $r=$e.Recognize([TimeSpan]::FromSeconds(4)); if($r -ne $null -and $r.Text){ [Console]::Out.WriteLine($r.Text); [Console]::Out.Flush() } } "
                + "} catch { [Console]::Out.WriteLine('__ERR__ ' + $_.Exception.Message); [Console]::Out.Flush() }";
            Process p = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", ps(script))
                .redirectErrorStream(true).start();
            stt = p;
            Runtime.getRuntime().addShutdownHook(new Thread(() -> { try { p.destroyForcibly(); } catch (Exception ignored) {} }));
            Thread t = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        line = line.trim();
                        if (line.equals("__READY__")) { micUp = true; Pet.say("Mic is on. Say 'hey claude' or hold the talk key (V).", "happy"); }
                        else if (line.startsWith("__ERR__")) { micUp = false; Pet.say("Mic problem: " + line.substring(7).trim(), "sad"); }
                        else if (!line.isEmpty()) onHeard(line);
                    }
                } catch (Exception ignored) {
                } finally { micUp = false; }
            }, "claudity-mic");
            t.setDaemon(true);
            t.start();
        } catch (Exception e) { Pet.say("Couldn't start the mic: " + e.getMessage(), "sad"); }
    }

    public static synchronized void stopMic() {
        if (stt != null) { try { stt.destroyForcibly(); } catch (Exception ignored) {} stt = null; }
        micUp = false;
    }

    private static void onHeard(String text) {
        long now = System.currentTimeMillis();
        if (speaking || now - speakEnd < 1200) return; // don't hear himself
        boolean ptt = now <= pttUntil;
        Matcher m = WAKE.matcher(text);
        String prompt;
        if (m.find() && (Config.d.wakeWord || ptt)) {
            prompt = text.substring(m.end()).trim();
            if (prompt.isEmpty()) prompt = "(the player just said hey)";
        } else if (ptt) {
            prompt = text.trim();
        } else return;
        Claudity.hear(prompt);
    }
}
