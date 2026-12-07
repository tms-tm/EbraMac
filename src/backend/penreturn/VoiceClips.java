package penreturn;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;

/**
 * Builds Kenya's natural voice ahead of time: every fixed line of the patient screen (the TXT table in
 * src/frontend/patient/app.js) is sent once to ILMU text-to-speech through AIHelper.speak and saved as
 * src/frontend/patient/voice/[lang]/[hash].mp3, with voice/index.txt listing what exists. The patient screen then
 * plays these files with no internet and sends nothing anywhere; a line with no clip (a number, Tamil, a chatbot
 * reply) uses the computer's own voice instead.
 *
 * Run from the project folder, with API_KEY set in config.txt:  java -cp bin penreturn.VoiceClips [voice_4]
 * Clips that already exist are kept, so a second run only fills gaps. Each new clip is a line in data/ai_log.txt.
 */
public class VoiceClips {
    static final String APP_JS = "src/frontend/patient/app.js";
    static final String OUT = "src/frontend/patient/voice";
    // the app's languages and ILMU's codes for them; Tamil (column 3) has no ILMU voice
    static final String[] LANGS = {"en", "bm", "zh"};
    static final String[] ILMU_LANGS = {"en", "ms", "zh"};

    public static void main(String[] args) throws IOException {
        String voice = args.length > 0 ? args[0] : "voice_4"; // ILMU's brighter voice; ASSUMPTION: to choose by listening
        FileManager fm = new FileManager();
        AIHelper ai = new AIHelper(fm.getConfig("API_KEY", ""), fm.getConfig("API_URL", ""), fm.getConfig("MODEL", ""));
        String js = new String(Files.readAllBytes(new File(APP_JS).toPath()), StandardCharsets.UTF_8);
        String[][] rows = readTexts(js);
        int made = 0, kept = 0, chars = 0;
        try {
            for (int l = 0; l < LANGS.length; l++) {
                new File(OUT + "/" + LANGS[l]).mkdirs();
                for (String[] row : rows) {
                    String text = row[l].trim();
                    if (text.isEmpty() || text.indexOf('{') >= 0) continue; // a gap for a number: not a fixed line
                    String hash = hash(voice + "|" + ILMU_LANGS[l] + "|" + text);
                    File f = new File(OUT + "/" + LANGS[l] + "/" + hash + ".mp3");
                    if (f.isFile() && f.length() > 0) { kept++; continue; }
                    byte[] audio = ai.speak(text, ILMU_LANGS[l], voice);
                    Files.write(f.toPath(), audio);
                    fm.appendAiLog(LocalDateTime.now().withNano(0).toString(), "VOICE-" + LANGS[l], "Kenya's voice clip " + hash, text);
                    made++;
                    chars += text.length();
                    System.out.println("  " + LANGS[l] + " " + hash + "  " + text);
                }
            }
        } catch (AIServiceException e) {
            System.out.println("Stopped: " + e.getMessage() + " The clips made so far are kept; run again to continue.");
        }
        int listed = writeIndex(voice, rows);
        System.out.println("Made " + made + " clips (" + chars + " characters sent), kept " + kept + ". voice/index.txt lists " + listed + ".");
    }

    /** Lists every clip on disk for this voice, so the patient screen knows which lines can be played. */
    static int writeIndex(String voice, String[][] rows) throws IOException {
        StringBuilder out = new StringBuilder("# Kenya's voice: ILMU ilmu-tts-v2.1. Rebuild with: java -cp bin penreturn.VoiceClips\n" + voice + "\n");
        int n = 0;
        for (int l = 0; l < LANGS.length; l++) {
            for (String[] row : rows) {
                String text = row[l].trim();
                if (text.isEmpty() || text.indexOf('{') >= 0) continue;
                String hash = hash(voice + "|" + ILMU_LANGS[l] + "|" + text);
                File f = new File(OUT + "/" + LANGS[l] + "/" + hash + ".mp3");
                String line = LANGS[l] + "|" + hash + "\n";
                if (f.isFile() && f.length() > 0 && out.indexOf(line) < 0) { out.append(line); n++; }
            }
        }
        new File(OUT).mkdirs();
        Files.write(new File(OUT + "/index.txt").toPath(), out.toString().getBytes(StandardCharsets.UTF_8));
        return n;
    }

    /** FNV-1a, 32 bits, over UTF-16 units, as 8 hex digits. app.js computes the same to find a line's clip. */
    static String hash(String s) {
        int h = 0x811c9dc5;
        for (int i = 0; i < s.length(); i++) {
            h ^= s.charAt(i);
            h *= 16777619;
        }
        String hex = Integer.toHexString(h);
        return "00000000".substring(hex.length()) + hex;
    }

    /**
     * The TXT table's rows of four strings (en, bm, zh, ta), read with String methods. Entries that are not a flat
     * list of four strings (the month names) are skipped.
     */
    static String[][] readTexts(String js) {
        int start = js.indexOf("const TXT = {");
        int end = start < 0 ? -1 : js.indexOf("\n};", start);
        if (end < 0) throw new IllegalArgumentException("No TXT table found in app.js.");
        String[][] rows = new String[400][];
        int count = 0;
        String[] strings = new String[16];
        int i = start + "const TXT = {".length();
        while (i < end) {
            char c = js.charAt(i);
            if (c == '/' && js.charAt(i + 1) == '/') { i = js.indexOf('\n', i); continue; }
            if (c != '[') { i++; continue; }
            // one value: [ 'a', "b", ... ], possibly with nested lists
            int found = 0, depth = 0;
            boolean nested = false;
            do {
                c = js.charAt(i);
                if (c == '[') { depth++; if (depth > 1) nested = true; i++; }
                else if (c == ']') { depth--; i++; }
                else if (c == '\'' || c == '"') {
                    StringBuilder sb = new StringBuilder();
                    i = literal(js, i, sb);
                    if (found < strings.length) strings[found] = sb.toString();
                    found++;
                } else i++;
            } while (depth > 0 && i < end);
            if (!nested && found == 4 && count < rows.length) {
                rows[count++] = new String[]{strings[0], strings[1], strings[2], strings[3]};
            }
        }
        String[][] out = new String[count][];
        for (int r = 0; r < count; r++) out[r] = rows[r];
        return out;
    }

    /** Reads the quoted string starting at i into sb; returns the index after its closing quote. */
    private static int literal(String js, int i, StringBuilder sb) {
        char q = js.charAt(i++);
        while (i < js.length() && js.charAt(i) != q) {
            char c = js.charAt(i++);
            if (c != '\\') { sb.append(c); continue; }
            char e = js.charAt(i++);
            if (e == 'n') sb.append('\n');
            else if (e == 'u') { sb.append((char) Integer.parseInt(js.substring(i, i + 4), 16)); i += 4; }
            else sb.append(e);
        }
        return i + 1;
    }
}
