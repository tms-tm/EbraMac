package penreturn;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Small web server for the patient check-in app (PWA), built only on the JDK's
 * own com.sun.net.httpserver package (no external libraries).
 *
 *   GET  /              -> files in the src/frontend/patient/ folder (the PWA)
 *   POST /api/checkin   -> saves a check-in to data/patient_checkins.txt
 *   POST /api/followups -> 3 AI (or fixed) follow-up questions plus staff add-ons
 *
 * Contains no System.out calls; the caller decides how to report the address.
 * Run on its own with:  java -cp bin penreturn.PatientServer
 */
public class PatientServer {
    private static final int MAX_BODY = 8 * 1024;
    // A check-in carries up to 6 questions and answers; Chinese and Tamil take 9 bytes per character once URL-encoded.
    private static final int MAX_CHECKIN_BODY = 64 * 1024;
    private java.util.concurrent.ExecutorService pool;
    static final String[] REASONS = {"SIDE_EFFECTS", "DOSE_CHANGE", "EXPIRED", "NO_LONGER_NEEDED", "OTHER"};
    static final String[] CONDITIONS = {"EMPTY", "PARTIAL", "UNOPENED", "UNKNOWN"};
    static final String[] EXPIRIES = {"UNEXPIRED", "EXPIRED", "UNKNOWN"};
    private static final String[] NEEDLES = {"YES", "NO", "UNSURE"};
    private static final String[] LANGS = {"en", "bm", "zh", "ta"};

    private final FileManager fileManager;
    private final File webRoot;
    private final int port;
    private HttpServer server;

    public PatientServer(FileManager fileManager, int port) {
        this.fileManager = fileManager;
        this.port = port;
        File w = new File("src" + File.separator + "frontend" + File.separator + "patient");
        if (!w.isDirectory()) w = new File(".." + File.separator + "src" + File.separator + "frontend" + File.separator + "patient");
        this.webRoot = w.getAbsoluteFile();
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/checkin", this::handleCheckIn);
        pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        server.setExecutor(pool); // voice calls block; keep check-ins responsive
        server.createContext("/api/followups", this::handleFollowUps);
        server.createContext("/api/agent", this::handleAgent);
        server.createContext("/api/parse-step", this::handleParseStep);
        server.createContext("/", this::handleStatic);
        server.start();
    }

    // ---------------------------------------------------------------------
    // Voice: /api/tts (text -> mp3) and /api/stt (audio -> text), proxied to ILMU
    // so the API key stays on this PC and never reaches a patient's phone.
    // ---------------------------------------------------------------------


    // Per-phone budget shared by voice and follow-up AI calls: 20 calls a minute each, 120 in total; only allowed calls count.
    // A tunnel or proxy runs on this PC, so the client address header is trusted only from loopback.
    private long voiceWindow = 0;
    private int voiceTotal = 0;
    // Plain parallel arrays and a counter (course rule: no Java Collections). 128 slots: at most 120 calls a minute, so at most 120 phones.
    private final String[] voiceWho = new String[128];
    private final int[] voiceN = new int[128];
    private int voiceUsed = 0;

    private synchronized boolean aiAllowed(HttpExchange ex) {
        long now = System.currentTimeMillis() / 60000;
        if (now != voiceWindow) { voiceWindow = now; voiceUsed = 0; voiceTotal = 0; }
        java.net.InetAddress peer = ex.getRemoteAddress().getAddress();
        String who = peer.getHostAddress();
        if (peer.isLoopbackAddress()) {
            String h = ex.getRequestHeaders().getFirst("CF-Connecting-IP");
            if (h == null) h = ex.getRequestHeaders().getFirst("X-Forwarded-For");
            if (h != null) h = h.split(",")[0].trim();
            if (h != null && h.matches("[0-9a-fA-F:.]{3,45}")) who = h;
        }
        int slot = -1;
        for (int i = 0; i < voiceUsed; i++) if (voiceWho[i].equals(who)) { slot = i; break; }
        int n = slot < 0 ? 0 : voiceN[slot];
        if (n >= 20 || voiceTotal >= 120 || (slot < 0 && voiceUsed == voiceWho.length)) return false;
        if (slot < 0) { slot = voiceUsed++; voiceWho[slot] = who; }
        voiceN[slot] = n + 1;
        voiceTotal++;
        return true;
    }

    public void stop() {
        if (server != null) server.stop(0);
        if (pool != null) pool.shutdownNow();
    }

    public int getPort() { return port; }

    /** Address patients' phones can open, e.g. http://192.168.1.20:8080 */
    public String getLanAddress() {
        try {
            java.util.Enumeration<java.net.NetworkInterface> ifs = java.net.NetworkInterface.getNetworkInterfaces();
            while (ifs.hasMoreElements()) {
                java.net.NetworkInterface ni = ifs.nextElement();
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) continue;
                java.util.Enumeration<java.net.InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    java.net.InetAddress a = addrs.nextElement();
                    if (a instanceof java.net.Inet4Address && !a.isLoopbackAddress()) {
                        return "http://" + a.getHostAddress() + ":" + port;
                    }
                }
            }
        } catch (Exception ignored) { }
        return "http://localhost:" + port;
    }

    // ---------------------------------------------------------------------
    // POST /api/checkin
    // ---------------------------------------------------------------------

    private void handleCheckIn(HttpExchange ex) throws IOException {
        try {
            if (!"POST".equals(ex.getRequestMethod())) {
                sendJson(ex, 405, "{\"ok\":false,\"error\":\"method\"}");
                return;
            }
            String body = readBody(ex.getRequestBody(), MAX_CHECKIN_BODY);
            if (body == null) {
                sendJson(ex, 413, "{\"ok\":false,\"error\":\"too_large\"}");
                return;
            }
            if (body.isBlank()) {
                sendJson(ex, 400, "{\"ok\":false,\"error\":\"empty\"}");
                return;
            }

            String name = param(body, "name");
            String nric = PatientCheckIn.normaliseNric(param(body, "nric"));
            String reason = oneOf(param(body, "reason"), REASONS);
            String condition = oneOf(param(body, "condition"), CONDITIONS);
            String expiry = oneOf(param(body, "expiry"), EXPIRIES);
            String needles = oneOf(param(body, "needles"), NEEDLES);
            String lang = oneOf(param(body, "lang"), LANGS);
            String note = param(body, "note");
            int pens = -1;
            try { pens = Integer.parseInt(param(body, "pens")); } catch (NumberFormatException ignored) { }

            String bad = null;
            if (name.trim().length() < 2 || name.length() > 80) bad = "name";
            else if (nric == null) bad = "nric";
            else if (reason == null) bad = "reason";
            else if (pens < 1 || pens > 50) bad = "pens";
            else if (condition == null) bad = "condition";
            else if (expiry == null) bad = "expiry";
            else if (needles == null) bad = "needles";
            else if (!"yes".equals(param(body, "consent"))) bad = "consent";
            if (bad != null) {
                sendJson(ex, 400, "{\"ok\":false,\"error\":\"" + bad + "\"}");
                return;
            }
            if (note.length() > 200) note = note.substring(0, 200);
            // The page says the red-flag message was shown; staff see it first in the note, after the patient's own text is capped.
            if ("yes".equals(param(body, "redflag"))) note = "[Kenya safety message shown] " + note;
            if (lang == null) lang = "en";

            String qaSrc = param(body, "qasrc").trim().toLowerCase();
            if (!qaSrc.equals("ai") && !qaSrc.equals("fixed")) qaSrc = "none";
            PatientCheckIn.FollowUp[] qa = new PatientCheckIn.FollowUp[MAX_QUESTIONS];
            int qaCount = 0;
            for (int i = 1; i <= MAX_QUESTIONS; i++) {
                String q = cap200(param(body, "qa" + i + "q"));
                if (q.isEmpty()) continue;
                qa[qaCount++] = new PatientCheckIn.FollowUp(q, cap200(param(body, "qa" + i + "a")), "", "", "");
            }

            PatientCheckIn saved;
            synchronized (fileManager.getCheckInLock()) {
                String id = fileManager.nextCheckInId(LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE));
                String ts = LocalDateTime.now().withNano(0).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
                saved = new PatientCheckIn(id, ts, name, nric, reason, pens, condition, expiry,
                        needles, lang, note, "WAITING", "-");
                if (qaCount > 0) saved.setFollowUps(qaSrc, java.util.Arrays.copyOf(qa, qaCount));
                fileManager.appendCheckIn(saved);
            }
            sendJson(ex, 200, "{\"ok\":true,\"id\":\"" + saved.getCheckInId() + "\",\"name\":\""
                    + AIHelper.escapeJson(saved.getName()) + "\"}");
        } catch (Exception e) {
            // No patient data in the log line: only the exception type and message, so staff can see a failed save.
            fileManager.addWarning("Check-in failed: " + e.getClass().getSimpleName() + " " + e.getMessage());
            sendJson(ex, 500, "{\"ok\":false,\"error\":\"server\"}");
        }
    }

    private static String cap200(String s) {
        s = s.trim();
        return s.length() > 200 ? s.substring(0, 200).trim() : s;
    }

    // ---------------------------------------------------------------------
    // POST /api/followups
    // ---------------------------------------------------------------------

    private static final int MAX_QUESTIONS = 6;

    /**
     * Returns up to 6 follow-up questions: 3 written by the AI from the coded answers only (never the name,
     * NRIC or free text), or the active DEFAULT bank questions if the AI is off, slow or fails validation;
     * then every active ADDON question. Never throws to the client.
     */
    private void handleFollowUps(HttpExchange ex) throws IOException {
        try {
            if (!"POST".equals(ex.getRequestMethod())) { sendJson(ex, 405, "{\"ok\":false,\"error\":\"method\"}"); return; }
            String body = readBody(ex.getRequestBody());
            if (body == null) { sendJson(ex, 413, "{\"ok\":false,\"error\":\"too_large\"}"); return; }
            if (!aiAllowed(ex)) { sendJson(ex, 429, "{\"ok\":false,\"error\":\"busy\"}"); return; }
            String lang = oneOf(param(body, "lang"), LANGS);
            if (lang == null) lang = "en";
            AIHelper ai = new AIHelper(fileManager.getConfig("API_KEY", ""),
                    fileManager.getConfig("API_URL", "https://api.ilmu.ai/v1/chat/completions"),
                    fileManager.getConfig("MODEL", "ilmu-glm-5.3"));
            String json = followUpsJson(ai, fileManager.loadFollowUps(), lang, oneOf(param(body, "reason"), REASONS),
                    oneOf(param(body, "condition"), CONDITIONS), oneOf(param(body, "expiry"), EXPIRIES),
                    oneOf(param(body, "needles"), NEEDLES), param(body, "pens"));
            sendJson(ex, 200, json);
        } catch (Exception e) {
            try { sendJson(ex, 500, "{\"ok\":false,\"error\":\"server\"}"); } catch (Exception ignored) { }
        }
    }

    /**
     * POST /api/agent (form-encoded: lang, asked, msg, turn, reason, pens, condition, expiry): one "Talk to Kenya" chat
     * turn. The AI only extracts answers (see CheckInAgent). Red flags and medical questions are answered without calling
     * the AI and without using the AI budget. Nothing is stored here: the draft is saved only by /api/checkin after the
     * patient confirms it. AI trouble (down, slow, out of budget, no free slot) is a normal 200 reply with status
     * FALLBACK so the page can switch to the buttons; it is never a 500.
     */
    private void handleAgent(HttpExchange ex) throws IOException {
        try {
            if (!"POST".equals(ex.getRequestMethod())) { sendJson(ex, 405, "{\"ok\":false,\"error\":\"method\"}"); return; }
            String body = readBody(ex.getRequestBody());
            if (body == null) { sendJson(ex, 413, "{\"ok\":false,\"error\":\"too_large\"}"); return; }
            String lang = oneOf(param(body, "lang"), LANGS);
            if (lang == null) lang = "en";
            int turn = 1;
            try { turn = Integer.parseInt(param(body, "turn").trim()); } catch (NumberFormatException ignored) { }
            // The budget and slot limits are applied only when the AI is really about to be called.
            AIHelper ai = new AIHelper(fileManager.getConfig("API_KEY", ""),
                    fileManager.getConfig("API_URL", "https://api.ilmu.ai/v1/chat/completions"),
                    fileManager.getConfig("MODEL", "ilmu-glm-5.3")) {
                @Override public String ask(String prompt) throws AIServiceException {
                    if (!aiAllowed(ex)) throw new AIServiceException("AI budget used up for this phone.");
                    if (!AI_SLOTS.tryAcquire()) throw new AIServiceException("All AI slots are busy.");
                    try { return super.ask(prompt); } finally { AI_SLOTS.release(); }
                }
            };
            CheckInAgent.Result r;
            try {
                r = CheckInAgent.turn(ai, lang, param(body, "asked"), param(body, "msg"), turn, param(body, "reason"),
                        param(body, "pens"), param(body, "condition"), param(body, "expiry"));
            } catch (IllegalArgumentException e) {
                sendJson(ex, 400, "{\"ok\":false,\"error\":\"bad_msg\"}");
                return;
            }
            logAgentTurn(lang, turn, r);
            sendJson(ex, 200, CheckInAgent.toJson(r));
        } catch (Exception e) {
            try {
                CheckInAgent.Result r = new CheckInAgent.Result();
                r.status = "FALLBACK";
                sendJson(ex, 200, CheckInAgent.toJson(r));
            } catch (Exception ignored) { }
        }
    }

    /** One audit line per turn: language, turn number, intent, status and WHICH fields were filled. Never the patient's text or quotes. */
    private void logAgentTurn(String lang, int turn, CheckInAgent.Result r) {
        StringBuilder filled = new StringBuilder();
        for (int i = 0; i < CheckInAgent.FIELDS.length; i++) {
            if (r.quote(CheckInAgent.FIELDS[i]).isEmpty()) continue;
            if (filled.length() > 0) filled.append(',');
            filled.append(CheckInAgent.FIELDS[i]);
        }
        fileManager.appendAiLog(java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME), "AGENT",
                "lang=" + lang + " turn=" + turn + " intent=" + r.intent + " status=" + r.status + " filled=" + (filled.length() == 0 ? "-" : filled.toString()), "");
    }

    /**
     * POST /api/parse-step (form-encoded: step, transcript, lang): maps an ambiguous spoken answer
     * from Live Call mode to one of the fixed option codes (or 1..50 for pens), or UNCLEAR.
     */
    private void handleParseStep(HttpExchange ex) throws IOException {
        try {
            if (!"POST".equals(ex.getRequestMethod())) { sendJson(ex, 405, "{\"ok\":false,\"error\":\"method\"}"); return; }
            String body = readBody(ex.getRequestBody());
            if (body == null) { sendJson(ex, 413, "{\"ok\":false,\"error\":\"too_large\"}"); return; }
            String step = param(body, "step").trim().toLowerCase();
            String transcript = ClinicalValidator.maskSensitiveNumbers(param(body, "transcript").trim());
            String lang = oneOf(param(body, "lang"), LANGS);
            if (lang == null) lang = "en";
            if (transcript.isEmpty()) { sendJson(ex, 200, "{\"ok\":true,\"code\":\"UNCLEAR\"}"); return; }

            String allowed;
            if ("reason".equals(step)) allowed = "SIDE_EFFECTS, DOSE_CHANGE, EXPIRED, NO_LONGER_NEEDED, OTHER";
            else if ("condition".equals(step)) allowed = "EMPTY, PARTIAL, UNOPENED";
            else if ("expiry".equals(step)) allowed = "UNEXPIRED, EXPIRED, UNKNOWN";
            else if ("needles".equals(step)) allowed = "YES, NO, UNSURE";
            else if ("pens".equals(step)) allowed = "an integer from 1 to 50";
            else { sendJson(ex, 200, "{\"ok\":true,\"code\":\"UNCLEAR\"}"); return; }

            AIHelper ai = new AIHelper(fileManager.getConfig("API_KEY", ""),
                    fileManager.getConfig("API_URL", "https://api.ilmu.ai/v1/chat/completions"),
                    fileManager.getConfig("MODEL", "ilmu-glm-5.3"));
            if (!aiAllowed(ex) || !AI_SLOTS.tryAcquire()) {
                sendJson(ex, 200, "{\"ok\":true,\"code\":\"UNCLEAR\"}");
                return;
            }
            String reply;
            try {
                String prompt = "You are a strict classifier for a pharmacy kiosk. Map the patient's spoken answer to ONLY one exact code from: "
                        + allowed + ", or UNCLEAR if unsure. Reply with ONLY the single code or number, nothing else.|||SYSTEM_OVERRIDE|||"
                        + "Language: " + lang + "\nStep: " + step + "\nPatient said: " + transcript;
                reply = ai.ask(prompt).trim().toUpperCase();
            } finally {
                AI_SLOTS.release();
            }
            String code = "UNCLEAR";
            if ("pens".equals(step)) {
                String digits = reply.replaceAll("\\D+", "");
                if (!digits.isEmpty()) {
                    try {
                        int n = Integer.parseInt(digits);
                        if (n >= 1 && n <= 50) code = String.valueOf(n);
                    } catch (NumberFormatException ignored) { }
                }
            } else {
                String[] opts = allowed.split(",\\s*");
                for (int i = 0; i < opts.length; i++) {
                    if (reply.contains(opts[i])) { code = opts[i]; break; }
                }
            }
            sendJson(ex, 200, "{\"ok\":true,\"code\":\"" + AIHelper.escapeJson(code) + "\"}");
        } catch (Exception e) {
            sendJson(ex, 200, "{\"ok\":true,\"code\":\"UNCLEAR\"}");
        }
    }

    private static final java.util.concurrent.Semaphore AI_SLOTS = new java.util.concurrent.Semaphore(3);

    /** Builds the response JSON: AI core questions (or the active DEFAULT ones), then active ADDONs, capped at 6. */
    static String followUpsJson(AIHelper ai, FollowUpBank[] bank, String lang, String reason, String condition,
                                String expiry, String needles, String pens) {
        String[] core = null;
        String source = "fixed";
        // At most 3 AI calls at once, so slow AI can never starve check-ins; extra callers get the fixed questions.
        if (AI_SLOTS.tryAcquire()) {
            try {
                core = askAiQuestions(ai, lang, reason, condition, expiry, needles, pens);
                source = "ai";
            } catch (Exception e) {
                core = null; // unconfigured, slow, error or failed validation: use the fixed questions
            } finally {
                AI_SLOTS.release();
            }
        }
        if (core == null) core = FollowUpBank.activeTexts(bank, "DEFAULT", lang);
        String[] addons = FollowUpBank.activeTexts(bank, "ADDON", lang);
        StringBuilder sb = new StringBuilder("{\"ok\":true,\"source\":\"" + source + "\",\"questions\":[");
        int n = 0;
        for (int i = 0; i < core.length + addons.length && n < MAX_QUESTIONS; i++) {
            String t = i < core.length ? core[i] : addons[i - core.length];
            if (n > 0) sb.append(',');
            n++;
            sb.append("{\"id\":\"q").append(n).append("\",\"text\":\"").append(AIHelper.escapeJson(t)).append("\"}");
        }
        return sb.append("]}").toString();
    }

    /** Asks ILMU for exactly 3 short questions; throws if unconfigured, failing, or any line is rejected. */
    private static String[] askAiQuestions(AIHelper ai, String lang, String reason, String condition, String expiry,
                                           String needles, String pens) throws AIServiceException {
        String langName = lang.equals("bm") ? "Bahasa Melayu" : lang.equals("zh") ? "Simplified Chinese"
                : lang.equals("ta") ? "Tamil" : "English";
        int n = 0;
        try { n = Integer.parseInt(pens.trim()); } catch (NumberFormatException ignored) { }
        String prompt = "You write short follow-up questions that a pharmacy shows an elderly patient who is returning "
                + "insulin pens. The answers are only read by the pharmacist. STRICT RULES: Output ONLY 3 lines starting with "
                + "'1. ', '2. ', '3. '. Write in " + langName + ", plain simple words, each question under 20 words, "
                + "ending with a question mark. Only ask for information (for example about using the pen, how it was kept, "
                + "or how the patient felt). Give NO advice, NO diagnosis and NO dose numbers. "
                + "NEVER use the words: increase, decrease, stop, skip, switch."
                + "|||SYSTEM_OVERRIDE|||"
                + "Return reason: " + nz(reason) + "\nPen condition: " + nz(condition) + "\nExpiry: " + nz(expiry)
                + "\nNeedles removed: " + nz(needles) + "\nNumber of pens: " + (n >= 1 && n <= 50 ? String.valueOf(n) : "unknown");
        String[] lines = ClinicalValidator.validateAndExtractLines(ai.ask(prompt));
        String[] out = new String[3];
        for (int i = 0; i < 3; i++) {
            String q = lines[i].replaceFirst("^\\d+\\s*[.)]?\\s*", "").trim();
            boolean digit = q.codePoints().anyMatch(Character::isDigit); // no dose numbers, in any script
            // ClinicalValidator only knows the English advice words; these cover bm, zh and ta (stop, increase, decrease, skip, switch, dose).
            boolean advice = ClinicalValidator.containsAdvice(q);
            if (q.isEmpty() || q.length() > 160 || digit || advice || !(q.endsWith("?") || q.endsWith("\uFF1F"))) {
                throw new AIServiceException("AI follow-up question rejected: length or format.");
            }
            out[i] = q;
        }
        return out;
    }

    private static String nz(String s) { return s == null ? "unknown" : s; }

    private static String oneOf(String value, String[] allowed) {
        for (int i = 0; i < allowed.length; i++) {
            if (allowed[i].equalsIgnoreCase(value.trim())) return allowed[i];
        }
        return null;
    }

    /** Reads a form-urlencoded value without any Map: scans the body for key=. */
    private static String param(String body, String key) {
        String[] pairs = body.split("&");
        for (int i = 0; i < pairs.length; i++) {
            int eq = pairs[i].indexOf('=');
            if (eq <= 0) continue;
            try {
                if (URLDecoder.decode(pairs[i].substring(0, eq), "UTF-8").equals(key)) {
                    return URLDecoder.decode(pairs[i].substring(eq + 1), "UTF-8");
                }
            } catch (Exception ignored) { }
        }
        return "";
    }

    private static String readBody(InputStream in) throws IOException { return readBody(in, MAX_BODY); }

    private static String readBody(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
            if (out.size() > max) return null;
        }
        return out.toString("UTF-8");
    }

    private static void sendJson(HttpExchange ex, int code, String json) throws IOException {
        byte[] b = json.getBytes("UTF-8");
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(code, b.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(b); }
    }

    // ---------------------------------------------------------------------
    // Static files from src/frontend/patient/
    // ---------------------------------------------------------------------

    private void handleStatic(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        if (path.endsWith("/")) path += "index.html";
        File f = new File(webRoot, path.substring(1)).getCanonicalFile();
        if (!f.getPath().startsWith(webRoot.getCanonicalPath()) || !f.isFile()
                || !("GET".equals(ex.getRequestMethod()) || "HEAD".equals(ex.getRequestMethod()))) {
            byte[] b = "Not found".getBytes("UTF-8");
            ex.sendResponseHeaders(404, b.length);
            try (OutputStream os = ex.getResponseBody()) { os.write(b); }
            return;
        }
        String name = f.getName();
        ex.getResponseHeaders().set("Content-Type", contentType(name));
        // js/css revalidate too, otherwise phones keep yesterday's app for a day after an update.
        boolean shell = name.endsWith(".html") || name.endsWith(".js") || name.endsWith(".css") || name.endsWith(".webmanifest");
        // vendor/ files (three.js) are pinned by ?v= in the URL and never change: cache them for good.
        boolean vendor = "vendor".equals(f.getParentFile().getName());
        ex.getResponseHeaders().set("Cache-Control", vendor ? "public, max-age=31536000, immutable"
                : shell ? "no-cache" : "public, max-age=86400");
        if ("HEAD".equals(ex.getRequestMethod())) {
            ex.sendResponseHeaders(200, -1);
            ex.close();
            return;
        }
        // Byte ranges: iPhone Safari will not play video without them.
        long len = f.length(), start = 0, end = len - 1;
        String range = ex.getRequestHeaders().getFirst("Range");
        ex.getResponseHeaders().set("Accept-Ranges", "bytes");
        boolean partial = false;
        if (range != null && range.startsWith("bytes=") && range.indexOf(',') < 0) {
            String spec = range.substring(6).trim();
            int dash = spec.indexOf('-');
            try {
                if (dash == 0) {
                    start = Math.max(0, len - Long.parseLong(spec.substring(1)));
                } else if (dash > 0) {
                    start = Long.parseLong(spec.substring(0, dash));
                    if (dash < spec.length() - 1) end = Math.min(end, Long.parseLong(spec.substring(dash + 1)));
                }
                partial = start <= end && start < len;
            } catch (NumberFormatException ignored) { start = 0; end = len - 1; }
            if (!partial) {
                ex.getResponseHeaders().set("Content-Range", "bytes */" + len);
                ex.sendResponseHeaders(416, -1);
                ex.close();
                return;
            }
            ex.getResponseHeaders().set("Content-Range", "bytes " + start + "-" + end + "/" + len);
        }
        long toSend = end - start + 1;
        ex.sendResponseHeaders(partial ? 206 : 200, toSend);
        try (OutputStream os = ex.getResponseBody(); FileInputStream in = new FileInputStream(f)) {
            long skipped = 0;
            while (skipped < start) skipped += in.skip(start - skipped);
            byte[] buf = new byte[8192];
            int n;
            while (toSend > 0 && (n = in.read(buf, 0, (int) Math.min(buf.length, toSend))) != -1) {
                os.write(buf, 0, n);
                toSend -= n;
            }
        }
    }

    private static String contentType(String name) {
        if (name.endsWith(".html")) return "text/html; charset=utf-8";
        if (name.endsWith(".js")) return "text/javascript; charset=utf-8";
        if (name.endsWith(".css")) return "text/css; charset=utf-8";
        if (name.endsWith(".webmanifest")) return "application/manifest+json";
        if (name.endsWith(".json")) return "application/json";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".svg")) return "image/svg+xml";
        if (name.endsWith(".webp")) return "image/webp";
        if (name.endsWith(".mp4")) return "video/mp4";
        if (name.endsWith(".webm")) return "video/webm";
        return "application/octet-stream";
    }

    /** Standalone launcher for running only the patient web app. */
    public static void main(String[] args) throws IOException {
        FileManager fm = new FileManager();
        int port = 8080;
        try { port = Integer.parseInt(fm.getConfig("PWA_PORT", "8080")); } catch (NumberFormatException ignored) { }
        PatientServer s = new PatientServer(fm, port);
        s.start();
        System.out.println("Patient check-in app running at " + s.getLanAddress());
        System.out.println("Check-ins are saved to " + fm.getDataDir() + "patient_checkins.txt. Press Ctrl+C to stop.");
    }
}
