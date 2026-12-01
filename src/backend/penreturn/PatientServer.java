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
 *   GET  /   -> files in the src/frontend/patient/ folder
 *
 * The routes for pending visits, staff login and the rest are added with the web API
 * (see docs/superpowers/specs/2026-12-01-api-contract.md).
 * Contains no System.out calls; the caller decides how to report the address.
 * Run on its own with:  java -cp bin penreturn.PatientServer
 */
public class PatientServer {
    private static final int MAX_BODY = 8 * 1024;
    private java.util.concurrent.ExecutorService pool;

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
        // The patient screen runs on the pharmacy computer itself: reachable from this machine only.
        server = HttpServer.create(new InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), port), 0);
        pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        server.setExecutor(pool);
        server.createContext("/", this::handleStatic);
        server.start();
    }

    public void stop() {
        if (server != null) server.stop(0);
        if (pool != null) pool.shutdownNow();
    }

    public int getPort() { return port; }

    /** Address of the patient screen on this computer, e.g. http://localhost:8080 */
    public String getLanAddress() {
        return "http://localhost:" + port;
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
        System.out.println("Patient screen running at " + s.getLanAddress() + ". Press Ctrl+C to stop.");
    }
}
