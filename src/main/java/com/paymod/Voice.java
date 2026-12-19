package com.paymod;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/**
 * Claudity's voice.
 *  OUT: a natural neural voice (same family of voices as Edge "Read Aloud"), falling back to your computer's own voice.
 *  IN : always-on microphone (Windows speech recognition on your PC). Say "hey claude ..." and he answers;
 *       he keeps listening for a while after that so you can just keep talking. No key to hold.
 */
public final class Voice {
    private static final String OS = System.getProperty("os.name", "").toLowerCase();
    private static final boolean WIN = OS.contains("win"), MAC = OS.contains("mac");

    /** "hey claude", "hay cloud", "yo claude", or just "claude ..." at the start of a sentence. */
    private static final String STRONG = "claude|claudity|clawed|clawd|claud|claudia";
    private static final String WEAK = "cloudy|clody|clode|clowd|cloud|clod|clyde|colt";
    private static final Pattern WAKE = Pattern.compile(
        "(?i)^\\W*(?:(?:hey|hay|hi|hello|ok|okay|yo|oi|a|hate)\\W+(?:" + STRONG + "|" + WEAK + ")|(?:" + STRONG + "))\\b[\\s,.!?:;-]*");
    private static final Pattern BYE = Pattern.compile(
        "(?i)^\\W*(?:bye|goodbye|see you|that'?s all|never ?mind|stop listening|thanks|thank you)\\b.{0,24}$");
    private static final Pattern MONEY = Pattern.compile("\\$([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([kKmMbB])?");

    private static final String TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4";
    private static final String CHROMIUM = "130.0.2849.68";

    private static Process tts, stt;
    private static volatile boolean speaking, micUp, cancel;
    private static volatile long speakEnd, convoUntil;
    private static volatile String lastEngine = "none";
    private static volatile SourceDataLine line;

    private Voice() {}

    public static boolean isSpeaking() { return speaking; }
    public static boolean micRunning() { return micUp; }
    public static boolean listening() { return micUp && System.currentTimeMillis() < convoUntil; }
    public static String engine() { return lastEngine; }

    /** Stops whatever he is saying right now. */
    public static void shutUp() {
        cancel = true;
        SourceDataLine l = line;
        if (l != null) { try { l.stop(); l.flush(); } catch (Exception ignored) {} }
        Process p = tts;
        if (p != null && p.isAlive()) p.destroyForcibly();
    }

    // ------------------------------------------------------------------ text cleanup

    /** Turns text into something that sounds right when spoken. */
    static String cleanForSpeech(String t) {
        String s = t.replaceAll("[*_`#>~|\\[\\]]", " ").replaceAll("[\\p{So}\\p{Cn}\\p{Cs}]", "");
        s = s.replaceAll("(?i)\\bwsg\\b", "what's good").replaceAll("(?i)\\bwsp\\b", "what's up")
            .replaceAll("(?i)\\bgng\\b", "gang").replaceAll("(?i)\\bngl\\b", "not gonna lie")
            .replaceAll("(?i)\\bfr\\b", "for real").replaceAll("(?i)\\bidk\\b", "I don't know")
            .replaceAll("(?i)\\btbh\\b", "to be honest").replaceAll("(?i)\\bbc\\b", "because")
            .replaceAll("(?i)\\bnahh+\\b", "nah").replaceAll("(?i)\\bdsmp\\b", "D S M P")
            .replaceAll("(?i)\\bah\\b", "auction house").replaceAll("(?i)/ah\\b", "auction house");
        Matcher m = MONEY.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String suf = m.group(2) == null ? "" : switch (m.group(2).toLowerCase()) {
                case "k" -> " thousand"; case "m" -> " million"; case "b" -> " billion"; default -> "";
            };
            m.appendReplacement(sb, Matcher.quoteReplacement(m.group(1) + suf + " dollars"));
        }
        m.appendTail(sb);
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    private static String ps(String script) {
        return Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
    }

    // ------------------------------------------------------------------ talking

    public static void speak(String text, String mood) {
        if (!Config.d.voiceOut) return;
        final String clean = cleanForSpeech(text);
        if (clean.isEmpty()) return;
        shutUp();
        Thread t = new Thread(() -> {
            synchronized (Voice.class) {
                cancel = false;
                speaking = true;
                try {
                    boolean ok = false;
                    try { ok = speakNeural(clean, mood); }
                    catch (Throwable e) { Dbg.log("neural voice failed: " + e); }
                    if (!ok && !cancel) { lastEngine = "computer voice"; speakLocal(clean, mood); }
                } finally {
                    speakEnd = System.currentTimeMillis();
                    speaking = false;
                }
            }
        }, "claudity-voice");
        t.setDaemon(true);
        t.start();
    }

    private static String esc(String s) {
        return s.replace("&", "and").replace("<", " ").replace(">", " ").replace("\"", "'");
    }

    /** Neural voice over the Read Aloud WebSocket. Returns true if audio was played. */
    private static boolean speakNeural(String text, String mood) throws Exception {
        int rate = Config.d.voiceRate + switch (mood == null ? "" : mood) {
            case "sad" -> -8; case "angry" -> 6; case "laughing", "happy" -> 4; case "surprised" -> 8; case "smug" -> -4; default -> 0;
        };
        int pitch = switch (mood == null ? "" : mood) { case "sad" -> -4; case "surprised", "laughing" -> 4; default -> 0; };
        byte[] pcm = synth(text, Config.d.voice, rate, pitch);
        if (pcm == null || pcm.length < 2000 || cancel) return false;
        lastEngine = "neural " + Config.d.voice;
        AudioFormat fmt = new AudioFormat(24000f, 16, 1, true, false);
        try (AudioInputStream in = new AudioInputStream(new ByteArrayInputStream(pcm), fmt, pcm.length / 2)) {
            SourceDataLine l = AudioSystem.getSourceDataLine(fmt);
            l.open(fmt);
            line = l;
            l.start();
            byte[] buf = new byte[4096];
            int n;
            while (!cancel && (n = in.read(buf)) > 0) l.write(buf, 0, n);
            if (!cancel) l.drain();
            l.stop();
            l.close();
            line = null;
        }
        return true;
    }

    private static String gec() throws Exception {
        long ticks = Instant.now().getEpochSecond() + 11644473600L;
        ticks -= ticks % 300;
        ticks *= 10_000_000L;
        byte[] h = MessageDigest.getInstance("SHA-256").digest((ticks + TOKEN).getBytes(StandardCharsets.US_ASCII));
        StringBuilder sb = new StringBuilder();
        for (byte b : h) sb.append(String.format("%02X", b));
        return sb.toString();
    }

    private static final class Collector implements WebSocket.Listener {
        final ByteArrayOutputStream audio = new ByteArrayOutputStream();
        final CompletableFuture<Boolean> done = new CompletableFuture<>();
        private final StringBuilder txt = new StringBuilder();
        private final ByteArrayOutputStream bin = new ByteArrayOutputStream();

        @Override public void onOpen(WebSocket ws) { ws.request(1); }

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            txt.append(data);
            if (last) {
                String s = txt.toString();
                txt.setLength(0);
                if (s.contains("Path:turn.end")) done.complete(true);
            }
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket ws, ByteBuffer data, boolean last) {
            byte[] b = new byte[data.remaining()];
            data.get(b);
            bin.write(b, 0, b.length);
            if (last) {
                byte[] all = bin.toByteArray();
                bin.reset();
                if (all.length > 2) {
                    int hl = ((all[0] & 0xFF) << 8) | (all[1] & 0xFF);
                    if (hl + 2 <= all.length) {
                        String head = new String(all, 2, hl, StandardCharsets.UTF_8);
                        if (head.contains("Path:audio")) audio.write(all, 2 + hl, all.length - 2 - hl);
                    }
                }
            }
            ws.request(1);
            return null;
        }

        @Override public CompletionStage<?> onClose(WebSocket ws, int code, String reason) { done.complete(true); return null; }
        @Override public void onError(WebSocket ws, Throwable error) { done.completeExceptionally(error); }
    }

    /** Returns raw 24kHz 16-bit mono PCM, or null. */
    private static byte[] synth(String text, String voice, int ratePct, int pitchHz) throws Exception {
        String conn = UUID.randomUUID().toString().replace("-", "");
        String url = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1?TrustedClientToken=" + TOKEN
            + "&ConnectionId=" + conn + "&Sec-MS-GEC=" + gec() + "&Sec-MS-GEC-Version=1-" + CHROMIUM;
        Collector c = new Collector();
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
        WebSocket ws = http.newWebSocketBuilder()
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/" + CHROMIUM
                + " Safari/537.36 Edg/" + CHROMIUM)
            .connectTimeout(Duration.ofSeconds(6))
            .buildAsync(URI.create(url), c).get(8, TimeUnit.SECONDS);
        String ts = Instant.now().toString();
        ws.sendText("X-Timestamp:" + ts + "\r\nContent-Type:application/json; charset=utf-8\r\nPath:speech.config\r\n\r\n"
            + "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"false\"},"
            + "\"outputFormat\":\"riff-24khz-16bit-mono-pcm\"}}}}\r\n", true).get(5, TimeUnit.SECONDS);
        String ssml = "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='en-US'><voice name='" + voice + "'>"
            + "<prosody pitch='" + (pitchHz >= 0 ? "+" : "") + pitchHz + "Hz' rate='" + (ratePct >= 0 ? "+" : "") + ratePct + "%' volume='+0%'>"
            + esc(text) + "</prosody></voice></speak>";
        ws.sendText("X-RequestId:" + UUID.randomUUID().toString().replace("-", "") + "\r\nContent-Type:application/ssml+xml\r\nX-Timestamp:" + ts
            + "Z\r\nPath:ssml\r\n\r\n" + ssml, true).get(5, TimeUnit.SECONDS);
        try { c.done.get(25, TimeUnit.SECONDS); }
        finally { try { ws.sendClose(WebSocket.NORMAL_CLOSURE, "bye"); } catch (Exception ignored) {} }
        byte[] wav = c.audio.toByteArray();
        // skip the WAV header: audio samples start 8 bytes after the "data" tag
        int off = -1;
        for (int i = 0; i + 4 < Math.min(wav.length, 200); i++)
            if (wav[i] == 'd' && wav[i + 1] == 'a' && wav[i + 2] == 't' && wav[i + 3] == 'a') { off = i + 8; break; }
        if (off < 0) return null;
        byte[] pcm = new byte[wav.length - off];
        System.arraycopy(wav, off, pcm, 0, pcm.length);
        return pcm;
    }

    /** Backup voice: whatever voice the computer already has. */
    private static void speakLocal(String clean, String mood) {
        try {
            int rate = Math.max(-4, Math.min(4, Config.d.voiceRate / 4));
            ProcessBuilder pb;
            if (WIN) {
                pb = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", ps(
                    "Add-Type -AssemblyName System.Speech; $s=New-Object System.Speech.Synthesis.SpeechSynthesizer; "
                    + "$s.Rate=[int]$env:CLAUDITY_RATE; $s.Volume=100; $s.Speak($env:CLAUDITY_TEXT)"));
                pb.environment().put("CLAUDITY_TEXT", clean);
                pb.environment().put("CLAUDITY_RATE", String.valueOf(rate));
            } else if (MAC) {
                pb = new ProcessBuilder("say", "-r", String.valueOf(185 + rate * 10), clean);
            } else {
                pb = new ProcessBuilder("sh", "-c", "spd-say -w \"$CLAUDITY_TEXT\" || espeak \"$CLAUDITY_TEXT\"");
                pb.environment().put("CLAUDITY_TEXT", clean);
            }
            pb.redirectErrorStream(true);
            Process p = pb.start();
            tts = p;
            p.getInputStream().transferTo(java.io.OutputStream.nullOutputStream());
            p.waitFor();
        } catch (Exception ignored) {}
    }

    /** Lists installed local Windows voices (only used for the backup voice). */
    public static void listVoices(Consumer<String> out) {
        out.accept("Try: en-US-AndrewNeural, en-US-GuyNeural, en-US-BrianNeural, en-US-ChristopherNeural, en-US-EricNeural, en-US-SteffanNeural, en-GB-RyanNeural, en-AU-WilliamNeural");
        out.accept("Change it with:  /claudity voice en-US-GuyNeural");
    }

    // ------------------------------------------------------------------ hearing (always on, no key)

    public static synchronized void startMic() {
        if (stt != null && stt.isAlive()) return;
        if (!WIN) { Pet.say("Hearing you only works on Windows for now, but I can still talk.", "sad"); return; }
        try {
            String script =
                "[Console]::OutputEncoding=[Text.Encoding]::UTF8; "
                + "try { Add-Type -AssemblyName System.Speech; "
                + "$e=New-Object System.Speech.Recognition.SpeechRecognitionEngine; $e.SetInputToDefaultAudioDevice(); "
                + "$e.LoadGrammar((New-Object System.Speech.Recognition.DictationGrammar)); "
                + "[Console]::Out.WriteLine('__READY__'); [Console]::Out.Flush(); "
                + "while($true){ $r=$e.Recognize([TimeSpan]::FromSeconds(5)); if($r -ne $null -and $r.Text){ [Console]::Out.WriteLine($r.Text); [Console]::Out.Flush() } } "
                + "} catch { [Console]::Out.WriteLine('__ERR__ ' + $_.Exception.Message); [Console]::Out.Flush() }";
            Process p = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", ps(script))
                .redirectErrorStream(true).start();
            stt = p;
            Runtime.getRuntime().addShutdownHook(new Thread(() -> { try { p.destroyForcibly(); } catch (Exception ignored) {} }));
            Thread t = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String ln;
                    while ((ln = r.readLine()) != null) {
                        ln = ln.trim();
                        if (ln.equals("__READY__")) { micUp = true; Dbg.log("mic is on"); }
                        else if (ln.startsWith("__ERR__")) { micUp = false; Pet.say("Mic problem: " + ln.substring(7).trim() + ". Check Windows Settings > Privacy > Microphone and Speech.", "sad"); }
                        else if (!ln.isEmpty()) onHeard(ln);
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

    /** Speech-to-text slang fixes so "gng" / "wsg" come through as real words. */
    private static String fixHeard(String s) {
        return s.replaceAll("(?i)\\bwsg\\b", "what's good").replaceAll("(?i)\\bgng\\b", "gang").trim();
    }

    private static void onHeard(String raw) {
        long now = System.currentTimeMillis();
        Dbg.log("heard: " + raw);
        if (speaking || now - speakEnd < 1300) return; // never listen to himself
        String text = fixHeard(raw);
        Matcher m = WAKE.matcher(text);
        boolean woke = m.find() && m.end() > 0;
        if (woke) {
            String prompt = text.substring(m.end()).trim();
            convoUntil = now + 25_000;
            if (prompt.isEmpty()) { Pet.wake(); return; }       // "hey claude" alone: he answers, then you just keep talking
            Claudity.hear(prompt);
            return;
        }
        if (now < convoUntil && Config.d.convoMode) {
            if (BYE.matcher(text).matches()) { convoUntil = 0; Pet.say("Bet. Holler if you need me.", "smug"); Voice.speak("Bet. Holler if you need me.", "smug"); return; }
            if (text.split("\\s+").length < 2 && text.length() < 4) return; // ignore noise
            convoUntil = now + 25_000;
            Claudity.hear(text);
        }
    }

    /** Called by the brain after he answers, so the listening window keeps going. */
    public static void keepListening() {
        if (Config.d.convoMode) convoUntil = System.currentTimeMillis() + 25_000;
    }
}
