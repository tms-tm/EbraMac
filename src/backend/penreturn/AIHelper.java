package penreturn;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

/**
 * Service class handling the single AI capability of the PenReturn system.
 * Sends structured prompts to the ILMUCode API endpoint via HttpURLConnection with strict timeouts,
 * parses JSON replies using String.indexOf/substring, and holds the counselling prompt and the 5-step fallback
 * checklist. Replies are checked by ClinicalValidator.
 *
 * ZERO System.out or Scanner calls (Logic/UI separation rule).
 */
public class AIHelper {
    private final String apiKey;
    private final String apiUrl;
    private final String model;

    public AIHelper(String apiKey, String apiUrl, String model) {
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.apiUrl = apiUrl != null ? apiUrl.trim() : "";
        this.model = (model != null && !model.trim().isEmpty()) ? model.trim() : "ilmu-glm-5.3";
    }

    /** True when there is a real API key (not empty, not the example text). */
    boolean isConfigured() {
        return !(apiKey.isEmpty() || apiKey.equalsIgnoreCase("YOUR_ACTUAL_API_KEY") ||
                apiKey.equalsIgnoreCase("YOUR_API_KEY_HERE") || apiKey.equalsIgnoreCase("dummy"));
    }

    /**
     * Executes an HTTP POST request to the ILMUCode API endpoint with strict timeouts.
     * All AI interactions go through this single method.
     *
     * @param prompt The complete input prompt
     * @return Extracted raw text reply from the AI
     * @throws AIServiceException on connection error, timeout, non-200 HTTP code, or empty key
     */
    public String ask(String prompt) throws AIServiceException {
        if (!isConfigured()) {
            throw new AIServiceException("AI Service is unconfigured: valid API_KEY missing in config.txt.");
        }

        String destinationUrl = this.apiUrl;
        if (destinationUrl.isEmpty()) {
            destinationUrl = "https://api.ilmu.ai/v1/chat/completions";
        }

        HttpURLConnection conn = null;
        try {
            URL url = URI.create(destinationUrl).toURL();
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(5000); // 5000 ms connect timeout
            conn.setReadTimeout(8000);    // 8000 ms read timeout
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);

            // one generic message: whatever the task needs is part of the prompt (spec 5.7)
            String jsonPayload = "{\"model\":\"" + escapeJson(model) + "\"," +
                    "\"messages\":[{\"role\":\"user\",\"content\":\"" + escapeJson(prompt) + "\"}]," +
                    "\"temperature\":0.2," +
                    "\"max_tokens\":1200}"; // 600 cut off 2 of 4 live health summaries (7 Dec 2026); the checks still cap length

            byte[] postData = jsonPayload.getBytes(StandardCharsets.UTF_8);
            conn.setRequestProperty("Content-Length", String.valueOf(postData.length));

            try (OutputStream os = conn.getOutputStream()) {
                os.write(postData);
                os.flush();
            }

            int responseCode = conn.getResponseCode();
            if (responseCode != 200) {
                // the error body is never read: it could echo the key into the log
                throw new AIServiceException("AI Service returned HTTP status " + responseCode + ".");
            }

            StringBuilder responseBody = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    responseBody.append(line).append("\n");
                }
            }

            return extractTextFromJson(responseBody.toString()).replace(apiKey, "[KEY]");

        } catch (AIServiceException ase) {
            throw ase;
        } catch (Exception e) {
            // not e.getMessage(): a bad header value, for one, quotes the key
            throw new AIServiceException("AI Service network/protocol failure (" + e.getClass().getSimpleName() + ").", e);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    /**
     * ILMU text-to-speech: one fixed line of the patient screen, spoken by Kenya, as MP3 bytes. Audio is not text, so
     * this is the one AI call that does not go through ask(); it uses the same key, connection rules and fallback
     * exception. Only VoiceClips calls it, ahead of time: patient words are never sent.
     *
     * @param language ILMU's code: en, ms or zh (ILMU has no Tamil voice)
     * @param voice ILMU voice id, such as voice_4
     */
    public byte[] speak(String text, String language, String voice) throws AIServiceException {
        if (!isConfigured()) {
            throw new AIServiceException("AI Service is unconfigured: valid API_KEY missing in config.txt.");
        }
        String base = apiUrl.isEmpty() ? "https://api.ilmu.ai/v1/chat/completions" : apiUrl;
        if (!base.endsWith("/chat/completions")) {
            throw new AIServiceException("The natural voice needs an ILMU API_URL ending in /chat/completions.");
        }
        String speechUrl = base.substring(0, base.length() - "/chat/completions".length()) + "/audio/speech";
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) URI.create(speechUrl).toURL().openConnection();
            conn.setRequestMethod("POST");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(30000); // a long line takes a while to synthesise
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Accept", "audio/mpeg");
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);
            // speed 0.9: a little slower, as the browser voice (ASSUMPTION, to test with older volunteers)
            String json = "{\"model\":\"ilmu-tts-v2.1\",\"input\":\"" + escapeJson(text) + "\",\"voice\":\"" + escapeJson(voice)
                    + "\",\"language\":\"" + escapeJson(language) + "\",\"speed\":0.9,\"response_format\":\"mp3\",\"sample_rate\":24000}";
            byte[] postData = json.getBytes(StandardCharsets.UTF_8);
            conn.setRequestProperty("Content-Length", String.valueOf(postData.length));
            try (OutputStream os = conn.getOutputStream()) {
                os.write(postData);
            }
            int responseCode = conn.getResponseCode();
            if (responseCode != 200) {
                throw new AIServiceException("AI Service returned HTTP status " + responseCode + ".");
            }
            byte[] audio;
            try (InputStream in = conn.getInputStream()) {
                audio = in.readNBytes(MAX_CLIP_BYTES + 1);
            }
            if (!isMp3(audio)) {
                throw new AIServiceException("The voice reply was not a complete MP3 clip.");
            }
            return audio;
        } catch (AIServiceException ase) {
            throw ase;
        } catch (Exception e) {
            throw new AIServiceException("AI Service network/protocol failure (" + e.getClass().getSimpleName() + ").", e);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    static final int MAX_CLIP_BYTES = 2 * 1024 * 1024;

    /** An MP3 starts with an ID3 tag or a frame sync (11 set bits); anything else, or an over-long reply, is refused. */
    static boolean isMp3(byte[] b) {
        if (b == null || b.length < 4 || b.length > MAX_CLIP_BYTES) return false;
        boolean id3 = b[0] == 'I' && b[1] == 'D' && b[2] == '3';
        boolean frame = (b[0] & 0xFF) == 0xFF && (b[1] & 0xE0) == 0xE0;
        return id3 || frame;
    }

    /**
     * The whole counselling prompt: the task, then reasons, conditions, expiry statuses and counts of every
     * group. Only checked codes and numbers go in (call visit.validate first): no names, notes or identifiers.
     */
    public static String counsellingPrompt(PendingReturn visit, LocalDate today) {
        StringBuilder p = new StringBuilder();
        p.append("You help a pharmacist counsel a patient who is returning injectable pen devices.\n")
         .append("TASK: write exactly 3 non-diagnostic counselling questions, in English, for the pharmacist to ask.\n")
         .append("RULES:\n")
         .append("- Output only 3 lines, starting \"1. \", \"2. \" and \"3. \". Each line has at most 25 words.\n")
         .append("- Every line is only a question and ends with ?. No digits, no units, no diagnosis.\n")
         .append("- Never advise or instruct the patient to increase, decrease, reduce, adjust, change, stop, skip or switch a dose or medicine ")
         .append("(Bahasa Melayu: tambah, kurangkan, laraskan, ubah, berhenti, langkau, tukar), not even as a suggestion such as ")
         .append("\"Why not skip a dose?\" or \"Should you reduce your dose?\".\n")
         .append("- A line using one of those words must be a plain question about the past, starting Why did, When did, Did, Was, Were, Has or Have.\n")
         .append("- If a reason is SIDE_EFFECTS, one question must ask the patient to discuss it with their prescriber.\n")
         .append("- If pens are UNOPENED and UNEXPIRED, ask why they were not used. If EXPIRED, ask about storage or supply.\n")
         .append("RETURN DETAILS:\n");
        for (int i = 0; i < visit.getGroupCount(); i++) {
            PendingReturn.Group g = visit.getGroup(i);
            p.append("- Group ").append(i + 1).append(": reason=").append(g.reason).append(", condition=").append(g.condition)
             .append(", expiry status=").append(g.expiryStatus(today)).append(", pens=").append(g.penCount).append('\n');
        }
        p.append("- Loose needles: ").append(visit.getLooseNeedles());
        return p.toString();
    }

    /**
     * Extracts choices[0].message.content using String.indexOf and substring only. A missing, null or
     * non-text content is a failure: no other field is ever used instead. So is a reply the server cut off at
     * max_tokens: a live health summary once stopped mid-sentence and every other check passed (7 Dec 2026).
     */
    public String extractTextFromJson(String json) throws AIServiceException {
        if (json == null) {
            throw new AIServiceException("Empty JSON response.");
        }
        if (json.replaceAll("\\s", "").contains("\"finish_reason\":\"length\"")) {
            throw new AIServiceException("AI reply was cut off before it ended.");
        }

        int quoteStart = -1;
        for (int key = json.indexOf("\"content\""); key >= 0; key = json.indexOf("\"content\"", key + 1)) {
            int i = skipSpace(json, key + 9);
            if (i >= json.length() || json.charAt(i) != ':') continue; // the word as a value, not the key
            i = skipSpace(json, i + 1);
            if (i < json.length() && json.charAt(i) == '"') quoteStart = i;
            break;
        }
        if (quoteStart < 0) {
            throw new AIServiceException("The AI response has no message content.");
        }

        int quoteEnd = -1;
        for (int i = quoteStart + 1; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '"') {
                int backslashCount = 0;
                int j = i - 1;
                while (j >= quoteStart && json.charAt(j) == '\\') {
                    backslashCount++;
                    j--;
                }
                if (backslashCount % 2 == 0) {
                    quoteEnd = i;
                    break;
                }
            }
        }

        if (quoteEnd == -1) {
            throw new AIServiceException("Unterminated string in AI JSON response.");
        }

        String rawContent = json.substring(quoteStart + 1, quoteEnd);
        return unescapeJson(rawContent);
    }

    private static int skipSpace(String s, int i) {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        return i;
    }

    /**
     * Escapes standard JSON special characters.
     */
    public static String escapeJson(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < ' ') {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                    break;
            }
        }
        return sb.toString();
    }

    /**
     * Unescapes standard JSON escape sequences without external libraries.
     */
    public static String unescapeJson(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char next = s.charAt(i + 1);
                switch (next) {
                    case '"': sb.append('"'); i++; break;
                    case '\\': sb.append('\\'); i++; break;
                    case '/': sb.append('/'); i++; break;
                    case 'b': sb.append('\b'); i++; break;
                    case 'f': sb.append('\f'); i++; break;
                    case 'n': sb.append('\n'); i++; break;
                    case 'r': sb.append('\r'); i++; break;
                    case 't': sb.append('\t'); i++; break;
                    case 'u':
                        if (i + 5 < s.length()) {
                            try {
                                int code = Integer.parseInt(s.substring(i + 2, i + 6), 16);
                                sb.append((char) code);
                                i += 5;
                            } catch (NumberFormatException e) {
                                sb.append(c);
                            }
                        } else {
                            sb.append(c);
                        }
                        break;
                    default:
                        sb.append(c);
                        break;
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /**
     * Standard 5-step fallback checklist displayed when the AI service fails or is unconfigured.
     */
    public static String[] getHardcodedChecklist() {
        return new String[]{
            "1. Ask why the pens were returned and check that the patient understands the reason.",
            "2. Verify remaining supply disposal timeline and adherence history.",
            "3. Check for any unresolved symptoms, discomfort, or adverse reactions.",
            "4. Reiterate safe home storage and needle disposal precautions.",
            "5. Advise contacting the prescribing clinician or clinic for any replacement prescription needs."
        };
    }
}
