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
 * Small web server for the patient screens, built only on the JDK's own com.sun.net.httpserver
 * package (no external libraries). It listens on this computer only (127.0.0.1).
 *
 *   GET  /               -> files in the src/frontend/patient/ folder
 *   GET  /staff/...      -> files in the src/frontend/staff/ folder
 *   GET  /api/state      -> checked languages, voice languages, number of pending visits, whether Kenya may move
 *   POST /api/visits     -> a patient's pending visit (JSON), answers {"ok":true,"visitNo":"V-014"}
 *   GET  /api/placard    -> the patient placard text for one language
 *   POST /api/chat       -> one patient question {"language","question"} (en, bm), answered by Chatbot
 *   POST /api/match      -> what a patient said {"language","screen","transcript","confirming"} (en, bm), see SpeechMatcher
 *
 * The staff routes under /api/staff/ are in StaffApi (reference: docs/STAFF_API.md).
 * Only serve() and main() print; the server itself does not.
 * Run on its own with:  java -cp bin penreturn.PatientServer
 */
public class PatientServer {
    private static final int MAX_BODY = 8 * 1024;
    private java.util.concurrent.ExecutorService pool;

    private final PenReturnApp app;
    private final FileManager fileManager;
    private final File webRoot;
    private final int port;
    /** "" on the counter computer; a demo host's domain (PUBLIC_HOST in config.txt) when it is put online. */
    private final String publicHost;
    private HttpServer server;
    private final Chatbot chatbot;
    private final SpeechMatcher matcher;

    /** The app is shared with the caller (the staff window), so both see the same state. */
    public PatientServer(PenReturnApp app, int port) {
        this.app = app;
        this.chatbot = new Chatbot(app);
        this.matcher = new SpeechMatcher(app);
        this.fileManager = app.getFileManager();
        this.port = port;
        this.publicHost = fileManager.getConfig("PUBLIC_HOST", "").trim().toLowerCase();
        File w = new File("src" + File.separator + "frontend" + File.separator + "patient");
        if (!w.isDirectory()) w = new File(".." + File.separator + "src" + File.separator + "frontend" + File.separator + "patient");
        this.webRoot = w.getAbsoluteFile();
    }

    public void start() throws IOException {
        // The patient screen runs on the pharmacy computer itself: reachable from this machine only.
        // A public demo host (PUBLIC_HOST) listens on every interface behind the host's HTTPS proxy.
        server = HttpServer.create(publicHost.isEmpty() ? new InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), port)
                : new InetSocketAddress(port), 0);
        pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        server.setExecutor(pool);
        server.createContext("/api/state", this::handleState);
        server.createContext("/api/visits", this::handleVisits);
        server.createContext("/api/placard", this::handlePlacard);
        server.createContext("/api/chat", this::handleChat);
        server.createContext("/api/match", this::handleMatch);
        server.createContext("/api/staff/", new StaffApi(app, this)::handle);
        server.createContext("/", this::handleStatic);
        server.start();
    }

    public void stop() {
        if (server != null) server.stop(0);
        if (pool != null) pool.shutdownNow();
    }

    /** The port in use (the real one when started with port 0). */
    public int getPort() { return server != null ? server.getAddress().getPort() : port; }

    /** Address of the patient screen on this computer, e.g. http://localhost:8080 */
    public String getLanAddress() {
        return "http://localhost:" + getPort();
    }

    // ---------------------------------------------------------------------
    // Patient routes (no login). The page holds no business logic: Java checks everything.
    // ---------------------------------------------------------------------

    private static final String[] LANGS = PendingReturn.LANGS;

    /** The languages a fluent speaker has checked (config CHECKED_LANGUAGES). Unchecked languages are never offered. */
    private String[] checkedLanguages() {
        String[] parts = fileManager.getConfig("CHECKED_LANGUAGES", "en").split(",");
        String[] out = new String[LANGS.length];
        int n = 0;
        for (int i = 0; i < parts.length; i++) {
            String code = parts[i].trim().toLowerCase();
            for (int k = 0; k < LANGS.length; k++) {
                if (LANGS[k].equals(code) && !contains(out, n, code)) out[n++] = code;
            }
        }
        if (n == 0) out[n++] = "en";
        return java.util.Arrays.copyOf(out, n);
    }

    private static boolean contains(String[] list, int count, String value) {
        for (int i = 0; i < count; i++) if (list[i].equals(value)) return true;
        return false;
    }

    private static String jsonList(String[] items) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.length; i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(AIHelper.escapeJson(items[i])).append('"');
        }
        return sb.append(']').toString();
    }

    /**
     * Only this computer's own pages may call the API: the Host must be localhost or 127.0.0.1 on our
     * port (stops DNS tricks), and a browser Origin, when sent, must be the same (stops other websites
     * from posting to us). Answers 403 and returns false otherwise.
     */
    boolean localOnly(HttpExchange ex) throws IOException {
        int p = getPort();
        String host = ex.getRequestHeaders().getFirst("Host");
        String origin = ex.getRequestHeaders().getFirst("Origin");
        boolean hostOk = host != null && (host.equalsIgnoreCase("localhost:" + p) || host.equals("127.0.0.1:" + p)
                || (!publicHost.isEmpty() && host.equalsIgnoreCase(publicHost)));
        boolean originOk = origin == null || origin.equalsIgnoreCase("http://localhost:" + p) || origin.equals("http://127.0.0.1:" + p)
                || (!publicHost.isEmpty() && origin.equalsIgnoreCase("https://" + publicHost));
        if (hostOk && originOk) return true;
        sendJson(ex, 403, "{\"ok\":false,\"error\":\"forbidden\",\"message\":\"Not allowed.\"}");
        return false;
    }

    static String errorJson(String code, String message) {
        return "{\"ok\":false,\"error\":\"" + AIHelper.escapeJson(code) + "\",\"message\":\"" + AIHelper.escapeJson(message) + "\"}";
    }

    static int statusFor(String code) {
        if ("full".equals(code) || "exists".equals(code)) return 409;
        if ("forbidden".equals(code)) return 403;
        if ("unauthorized".equals(code) || "login_failed".equals(code)) return 401;
        if ("not_found".equals(code)) return 404;
        if ("server".equals(code)) return 500;
        return 400;
    }

    private void handleState(HttpExchange ex) throws IOException {
        try {
            if (!localOnly(ex)) return;
            if (!"GET".equals(ex.getRequestMethod())) { sendJson(ex, 405, errorJson("method", "Use GET.")); return; }
            int[] n = new int[1];
            fileManager.loadPending(n, LocalDate.now().toString());
            String[] checked = checkedLanguages();
            // voice and chatbot are English and Bahasa Melayu only; both are offered without a key too
            // (Java matches speech itself, and the chatbot then shows the instruction sheet)
            String[] both = new String[2];
            int c = 0;
            for (int i = 0; i < checked.length; i++) if (checked[i].equals("en") || checked[i].equals("bm")) both[c++] = checked[i];
            String spoken = jsonList(java.util.Arrays.copyOf(both, c));
            sendJson(ex, 200, "{\"ok\":true,\"languages\":" + jsonList(checked) + ",\"pendingCount\":" + n[0]
                    + ",\"micLanguages\":" + spoken + ",\"chatLanguages\":" + spoken + ",\"motion\":" + app.isPatientMotion() + "}");
        } catch (RuntimeException e) {
            sendJson(ex, 500, errorJson("server", "Please see the pharmacist."));
        }
    }

    private void handlePlacard(HttpExchange ex) throws IOException {
        try {
            if (!localOnly(ex)) return;
            if (!"GET".equals(ex.getRequestMethod())) { sendJson(ex, 405, errorJson("method", "Use GET.")); return; }
            String q = ex.getRequestURI().getRawQuery();
            String lang = q == null ? "" : param(q, "lang").trim().toLowerCase();
            if (!contains(checkedLanguages(), checkedLanguages().length, lang)) {
                sendJson(ex, 400, errorJson("validation", "Language not available."));
                return;
            }
            sendJson(ex, 200, "{\"ok\":true,\"text\":\"" + AIHelper.escapeJson(fileManager.readInstructionFile(lang)) + "\"}");
        } catch (RuntimeException e) {
            sendJson(ex, 500, errorJson("server", "Please see the pharmacist."));
        }
    }

    /** POST /api/visits: builds a PendingReturn from the JSON and lets FileManager check and save it. */
    private void handleVisits(HttpExchange ex) throws IOException {
        try {
            Json root = postedObject(ex);
            if (root == null) return;
            PendingReturn p = parseVisit(root, "");
            if (!contains(checkedLanguages(), checkedLanguages().length, p.getLanguage())) {
                throw new ValidationException("Language not available.");
            }
            String visitNo = fileManager.addPending(p, LocalDate.now().toString());
            sendJson(ex, 200, "{\"ok\":true,\"visitNo\":\"" + visitNo + "\"}");
        } catch (ValidationException e) {
            String err = errorJson(e.getCode(), e.getMessage());
            if (e.getGroup() >= 0) err = err.substring(0, err.length() - 1) + ",\"group\":" + e.getGroup() + "}";
            sendJson(ex, statusFor(e.getCode()), err);
        } catch (RuntimeException e) {
            // never include the request in a message: a visit holds no names, but keep the habit
            sendJson(ex, 500, errorJson("server", "Please see the pharmacist."));
        }
    }

    /** POST /api/chat: one question, one reply. The question is never logged or echoed. */
    private void handleChat(HttpExchange ex) throws IOException {
        try {
            Json root = postedObject(ex);
            if (root == null) return;
            String lang = root.str("language", "");
            if (!contains(checkedLanguages(), checkedLanguages().length, lang)) throw new ValidationException("Language not available.");
            Chatbot.Answer a = chatbot.answer(lang, root.str("question", ""));
            sendJson(ex, 200, "{\"ok\":true,\"kind\":\"" + a.kind + "\",\"text\":\"" + AIHelper.escapeJson(a.text)
                    + "\",\"placard\":\"" + AIHelper.escapeJson(a.placard) + "\"}");
        } catch (ValidationException e) {
            sendJson(ex, statusFor(e.getCode()), errorJson(e.getCode(), e.getMessage()));
        } catch (RuntimeException e) {
            sendJson(ex, 500, errorJson("server", "Please see the pharmacist."));
        }
    }

    /** POST /api/match: one thing the patient said on one screen. What was said is never logged or echoed. */
    private void handleMatch(HttpExchange ex) throws IOException {
        try {
            Json root = postedObject(ex);
            if (root == null) return;
            String lang = root.str("language", "");
            String[] checked = checkedLanguages();
            if (!contains(checked, checked.length, lang)) throw new ValidationException("Language not available.");
            SpeechMatcher.Result r = matcher.answer(lang, root.str("screen", ""), root.str("transcript", ""),
                    root.bool("confirming", false), checked);
            sendJson(ex, 200, "{\"ok\":true,\"kind\":\"" + r.kind + "\",\"id\":\"" + r.id + "\",\"text\":\"" + AIHelper.escapeJson(r.text) + "\"}");
        } catch (ValidationException e) {
            sendJson(ex, statusFor(e.getCode()), errorJson(e.getCode(), e.getMessage()));
        } catch (RuntimeException e) {
            sendJson(ex, 500, errorJson("server", "Please see the pharmacist."));
        }
    }

    // ---- small helpers ----

    /** The JSON object of a local POST; answers the error itself and returns null for anything else. */
    private Json postedObject(HttpExchange ex) throws IOException, ValidationException {
        if (!localOnly(ex)) return null;
        if (!"POST".equals(ex.getRequestMethod())) { sendJson(ex, 405, errorJson("method", "Use POST.")); return null; }
        String type = ex.getRequestHeaders().getFirst("Content-Type");
        if (type == null || !type.toLowerCase().startsWith("application/json")) {
            sendJson(ex, 415, errorJson("validation", "Send JSON."));
            return null;
        }
        String body = readBody(ex.getRequestBody());
        if (body == null) { sendJson(ex, 413, errorJson("validation", "Request too large.")); return null; }
        Json root = Json.parse(body);
        if (!root.isObject()) throw new ValidationException("Bad request.");
        return root;
    }

    /** A visit in the JSON shape the patient page sends (also used for the staff's corrections and walk-ins). */
    static PendingReturn parseVisit(Json root, String defaultLanguage) throws ValidationException {
        int loose = wholeNumber(root, "looseNeedles", "Needles must be 0 to 100.");
        PendingReturn p = new PendingReturn(root.str("language", defaultLanguage), loose);
        Json groups = root.get("groups");
        if (root.get("needleOnly") != null && !root.get("needleOnly").isBool()) {
            throw new ValidationException("Needles only must be true or false.");
        }
        boolean needleOnly = root.bool("needleOnly", false);
        if (groups != null && !groups.isArray()) throw new ValidationException("Bad request.");
        int count = groups == null ? 0 : groups.size();
        if (needleOnly && count > 0) throw new ValidationException("A needles-only visit has no pens.");
        if (!needleOnly && count == 0 && loose < 1) {
            throw new ValidationException("Enter the needles or the pens you are returning.");
        }
        for (int i = 0; i < count; i++) {
            Json g = groups.at(i);
            if (g == null || !g.isObject()) throw new ValidationException("Bad request.");
            p.addGroup(new PendingReturn.Group(g.str("needle", ""), wholeNumber(g, "penCount", "Pens in a group must be 1 to 20."), g.str("condition", ""),
                    g.str("expiryMonth", ""), g.str("reason", "")));
        }
        return p;
    }

    /** Whole-number member; 0 if missing, but a member that is present and not a usable whole number is refused. */
    private static int wholeNumber(Json o, String key, String message) throws ValidationException {
        int v = o.integer(key, Integer.MIN_VALUE);
        if (o.get(key) != null && v == Integer.MIN_VALUE) throw new ValidationException(message);
        return o.get(key) == null ? 0 : v;
    }

    /** Reads a form-urlencoded value (or a query string value) without any Map: scans for key=. */
    static String param(String body, String key) {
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

    /** Reads the request body; null if it is longer than 8 KB. */
    static String readBody(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
            if (out.size() > MAX_BODY) return null;
        }
        return out.toString("UTF-8");
    }

    static void sendJson(HttpExchange ex, int code, String json) throws IOException {
        byte[] b = json.getBytes("UTF-8");
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(code, b.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(b); }
    }

    // ---------------------------------------------------------------------
    // Static files from src/frontend/patient/ and, under /staff/, src/frontend/staff/
    // ---------------------------------------------------------------------

    private void handleStatic(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        if (path.endsWith("/")) path += "index.html";
        File dir = webRoot;
        if (path.startsWith("/staff/")) {
            dir = new File(webRoot.getParentFile(), "staff");
            path = path.substring("/staff".length());
        }
        File f = new File(dir, path.substring(1)).getCanonicalFile();
        String root = dir.getCanonicalPath();
        if (!f.getPath().startsWith(root + File.separator) || !f.isFile()
                || !("GET".equals(ex.getRequestMethod()) || "HEAD".equals(ex.getRequestMethod()))) {
            byte[] b = "Not found".getBytes("UTF-8");
            ex.sendResponseHeaders(404, b.length);
            try (OutputStream os = ex.getResponseBody()) { os.write(b); }
            return;
        }
        String name = f.getName();
        ex.getResponseHeaders().set("Content-Type", contentType(name));
        // js/css revalidate too, otherwise phones keep yesterday's app for a day after an update.
        boolean shell = name.endsWith(".html") || name.endsWith(".js") || name.endsWith(".css") || name.endsWith(".webmanifest")
                || name.endsWith(".txt"); // the voice clip list changes when the clips are rebuilt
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
        if (name.endsWith(".woff2")) return "font/woff2";
        if (name.endsWith(".mp3")) return "audio/mpeg";
        if (name.endsWith(".txt")) return "text/plain; charset=utf-8";
        if (name.endsWith(".mp4")) return "video/mp4";
        if (name.endsWith(".webm")) return "video/webm";
        return "application/octet-stream";
    }

    /** Starts the web server on the configured port and prints the addresses; the server threads keep the program running. */
    static void serve(PenReturnApp app) throws IOException {
        FileManager fm = app.getFileManager();
        int port = 8080;
        try { port = Integer.parseInt(fm.getConfig("PWA_PORT", "8080")); } catch (NumberFormatException ignored) { }
        PatientServer s = new PatientServer(app, port);
        try {
            s.start();
        } catch (java.net.BindException e) {
            throw new IOException("Port " + port + " is already in use. Set another PWA_PORT in config.txt.", e);
        }
        String[] warnings = fm.getWarnings();
        for (int i = 0; i < warnings.length; i++) System.out.println("[WARNING] " + warnings[i]);
        fm.clearWarnings();
        System.out.println("PenReturn web server running. Patient screen: " + s.getLanAddress() + "/  Staff screens: "
                + s.getLanAddress() + "/staff/  Press Ctrl+C to stop.");
    }

    /** Standalone launcher for running only the web server. */
    public static void main(String[] args) {
        FileManager fm = new FileManager();
        try {
            AppLock.acquire(fm.getDataDir(), AppLock::askConsole); // before anything can write
            serve(new PenReturnApp(fm));
        } catch (IOException e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }
}
