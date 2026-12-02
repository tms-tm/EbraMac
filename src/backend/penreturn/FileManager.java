package penreturn;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Persistence manager adhering strictly to pure Java standard libraries and plain arrays.
 * Contains ZERO System.out or Scanner calls (Logic/UI separation rule).
 * Collects warnings and error logs in internal plain arrays for UI consumption.
 * Supports backward-compatible migration of legacy 5-field containers and 14-field returns,
 * creating *.bak backup files prior to migration.
 */
public class FileManager {
    private final String dataDir;
    private final String reportsDir;
    private final String configFile;

    // Config stored in parallel plain arrays (no HashMap/Map)
    private String[] configKeys = new String[16];
    private String[] configValues = new String[16];
    private int configCount = 0;

    // Operational warnings collected during loads (for UI presentation)
    private String[] loadWarnings = new String[32];
    private int warningCount = 0;
    private static final int MAX_WARNINGS = 200;
    /** Most users read from users.txt; later lines are ignored with a warning. */
    public static final int MAX_USERS = 50;

    /** For tests: keeps every data file in the given folder and uses the default settings. */
    FileManager(String testDataDir) {
        String d = testDataDir.endsWith(File.separator) ? testDataDir : testDataDir + File.separator;
        new File(d).mkdirs();
        this.dataDir = d;
        this.reportsDir = d;
        this.configFile = d + "config.txt";
        loadConfig();
    }

    public FileManager() {
        // Detect appropriate data directory
        File dirCheck = new File("data");
        if (dirCheck.exists() && dirCheck.isDirectory()) {
            this.dataDir = "data" + File.separator;
        } else {
            File parentData = new File(".." + File.separator + "data");
            if (parentData.exists() && parentData.isDirectory()) {
                this.dataDir = ".." + File.separator + "data" + File.separator;
            } else {
                dirCheck.mkdirs();
                this.dataDir = "data" + File.separator;
            }
        }

        // Initialize reports directory
        File repDir = new File("reports");
        if (!repDir.exists()) {
            repDir.mkdirs();
        }
        this.reportsDir = "reports" + File.separator;

        // Detect config file location
        if (new File("config.txt").exists()) {
            this.configFile = "config.txt";
        } else if (new File(dataDir + "config.txt").exists()) {
            this.configFile = dataDir + "config.txt";
        } else {
            this.configFile = "config.txt";
        }

        loadConfig();
    }

    // =========================================================================
    // WARNING & EVENT LOGGING (NO SYSTEM.OUT)
    // =========================================================================

    public synchronized void addWarning(String warning) {
        if (warning == null || warningCount >= MAX_WARNINGS) return; // shortcut: later warnings are dropped, raise MAX_WARNINGS if needed
        if (warningCount == loadWarnings.length) {
            String[] next = new String[loadWarnings.length * 2];
            for (int i = 0; i < loadWarnings.length; i++) next[i] = loadWarnings[i];
            loadWarnings = next;
        }
        loadWarnings[warningCount++] = warning;
    }

    public synchronized String[] getWarnings() {
        String[] copy = new String[warningCount];
        for (int i = 0; i < warningCount; i++) {
            copy[i] = loadWarnings[i];
        }
        return copy;
    }

    public void clearWarnings() {
        this.warningCount = 0;
    }

    // =========================================================================
    // CONFIGURATION
    // =========================================================================

    public void loadConfig() {
        File f = new File(configFile);
        if (!f.exists()) {
            addWarning("[CONFIG] " + configFile + " not found. Applying default configuration.");
            putConfig("API_KEY", "");
            putConfig("API_URL", "https://api.ilmu.ai/v1/chat/completions");
            putConfig("MODEL", "ilmu-glm-5.3");
            putConfig("BRANCH_ID", "B101");
            putConfig("COST_PER_PEN", "18.50");
            putConfig("PENBODY_STREAM", "PHARMACEUTICAL_PLASTIC_RECYCLING");
            putConfig("MAX_STORAGE_DAYS", "30");
            putConfig("FRONTEND", "WEB");
            putConfig("CHECKED_LANGUAGES", "en");
            putConfig("SHARPS_CAPACITY", "150");
            putConfig("PENBODY_CAPACITY", "100");
            putConfig("UI_MODE", "UNICODE");
            putConfig("USE_COLOR", "false");
            return;
        }

        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                int eq = line.indexOf('=');
                if (eq > 0) {
                    String k = line.substring(0, eq).trim();
                    String v = line.substring(eq + 1).trim();
                    putConfig(k, v);
                }
            }
        } catch (IOException e) {
            addWarning("[CONFIG ERROR] Could not read configuration: " + e.getMessage());
        }
    }

    public void putConfig(String key, String value) {
        for (int i = 0; i < configCount; i++) {
            if (configKeys[i].equalsIgnoreCase(key)) {
                configValues[i] = value;
                return;
            }
        }
        if (configCount == configKeys.length) {
            String[] newKeys = new String[configKeys.length * 2];
            String[] newVals = new String[configValues.length * 2];
            for (int i = 0; i < configKeys.length; i++) {
                newKeys[i] = configKeys[i];
                newVals[i] = configValues[i];
            }
            configKeys = newKeys;
            configValues = newVals;
        }
        configKeys[configCount] = key;
        configValues[configCount] = value;
        configCount++;
    }

    public String getConfig(String key, String defaultValue) {
        for (int i = 0; i < configCount; i++) {
            if (configKeys[i].equalsIgnoreCase(key)) {
                return configValues[i];
            }
        }
        return defaultValue;
    }

    public String[] getConfigKeys() {
        String[] copy = new String[configCount];
        for (int i = 0; i < configCount; i++) copy[i] = configKeys[i];
        return copy;
    }

    public String[] getConfigValues() {
        String[] copy = new String[configCount];
        for (int i = 0; i < configCount; i++) copy[i] = configValues[i];
        return copy;
    }

    // =========================================================================
    // BACKUP UTILITY (FOR ONE-TIME MIGRATION)
    // =========================================================================

    public boolean backupFile(String relativePath) {
        File src = new File(dataDir + relativePath);
        if (!src.exists()) return false;
        File bak = new File(dataDir + relativePath + ".bak");
        if (bak.exists()) return true; // Already backed up previously

        try {
            writeBytesAtomic(bak.toPath(), Files.readAllBytes(src.toPath()));
            return true;
        } catch (IOException e) {
            addWarning("[BACKUP ERROR] Failed to create backup for " + relativePath + ": " + e.getMessage());
            return false;
        }
    }

    /** Copies a data file that had unreadable lines to name.bad-<timestamp>, so a later save cannot destroy the evidence. */
    private void backupBad(String name) {
        String stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmssSSS"));
        try {
            byte[] now = Files.readAllBytes(new File(dataDir + name).toPath());
            File[] old = new File(dataDir).listFiles();
            for (int i = 0; old != null && i < old.length; i++) {
                // Same bad file as an earlier start: one copy is enough.
                if (old[i].getName().startsWith(name + ".bad-") && java.util.Arrays.equals(Files.readAllBytes(old[i].toPath()), now)) return;
            }
            Files.copy(new File(dataDir + name).toPath(), new File(dataDir + name + ".bad-" + stamp).toPath());
            addWarning(name + " had lines that could not be read. A copy was kept as " + name + ".bad-" + stamp);
        } catch (IOException e) {
            addWarning("Could not back up " + name + " before loading: " + e.getMessage());
        }
    }

    // =========================================================================
    // LOADERS (WITH BACKWARD COMPATIBILITY & MALFORMED LINE TOLERANCE)
    // =========================================================================

    public Staff[] loadUsers(int[] outCount) {
        Staff[] arr = new Staff[10];
        int count = 0;
        int bad = 0;
        File f = new File(dataDir + "users.txt");
        if (!f.exists()) {
            outCount[0] = 0;
            return arr;
        }

        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line;
            int lineNum = 0;
            while ((line = br.readLine()) != null) {
                lineNum++;
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] parts = splitPipe(line);
                if (parts.length < 4) {
                    addWarning(String.format("users.txt line %d malformed (expected 4 fields, got %d): %s",
                            lineNum, parts.length, line));
                    bad++;
                    continue;
                }
                String id = parts[0].trim();
                String name = parts[1].trim();
                String role = parts[2].trim().toUpperCase();
                String pin = parts[3].trim();

                Staff s;
                if (role.equals("PHARMACIST")) {
                    s = new Pharmacist(id, name, pin);
                } else if (role.equals("MANAGER") || role.equals("PHARMACYMANAGER")) {
                    s = new PharmacyManager(id, name, pin);
                } else if (role.equals("ADMIN") || role.equals("ADMINISTRATOR")) {
                    s = new Administrator(id, name, pin);
                } else {
                    s = new Pharmacist(id, name, pin);
                }

                if (count == MAX_USERS) {
                    addWarning("users.txt has more than " + MAX_USERS + " users; the rest are ignored.");
                    break;
                }
                if (count == arr.length) {
                    Staff[] next = new Staff[arr.length * 2];
                    for (int i = 0; i < arr.length; i++) next[i] = arr[i];
                    arr = next;
                }
                arr[count++] = s;
            }
        } catch (IOException e) {
            addWarning("Failed to read users.txt: " + e.getMessage());
        }
        if (bad > 0) backupBad("users.txt");

        outCount[0] = count;
        return arr;
    }

    /**
     * Loads containers from containers.txt.
     * Supports both new 6-field format (containerId|type|capacity|currentCount|status|sealedDate)
     * and old 5-field format (containerId|type|capacity|currentCount|status).
     * Backs up file to containers.txt.bak if migration is detected.
     */
    public CollectionContainer[] loadContainers(int[] outCount) {
        CollectionContainer[] arr = new CollectionContainer[10];
        int count = 0;
        int bad = 0;
        File f = new File(dataDir + "containers.txt");
        if (!f.exists()) {
            outCount[0] = 0;
            return arr;
        }

        boolean migrationNeeded = false;
        String penBodyStream = getConfig("PENBODY_STREAM", "PHARMACEUTICAL_PLASTIC_RECYCLING");

        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line;
            int lineNum = 0;
            while ((line = br.readLine()) != null) {
                lineNum++;
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] parts = splitPipe(line);
                if (parts.length < 5) {
                    addWarning(String.format("containers.txt line %d malformed: %s", lineNum, line));
                    bad++;
                    continue;
                }
                try {
                    String id = parts[0].trim();
                    String type = parts[1].trim().toUpperCase();
                    int cap = Integer.parseInt(parts[2].trim());
                    int curr = Integer.parseInt(parts[3].trim());
                    String status = parts[4].trim().toUpperCase();
                    String sealedDate = "-";

                    if (parts.length >= 6) {
                        sealedDate = parts[5].trim();
                    } else {
                        // Old 5-field format detected
                        migrationNeeded = true;
                        if ("SEALED".equalsIgnoreCase(status) || "COLLECTED".equalsIgnoreCase(status)) {
                            sealedDate = "MIGRATED";
                        }
                    }

                    CollectionContainer c;
                    if (type.equals("SHARPS")) {
                        c = new SharpsContainer(id, cap, curr, status, sealedDate);
                    } else {
                        c = new PenBodyContainer(id, cap, curr, status, sealedDate, penBodyStream);
                    }

                    if (count == arr.length) {
                        CollectionContainer[] next = new CollectionContainer[arr.length * 2];
                        for (int i = 0; i < arr.length; i++) next[i] = arr[i];
                        arr = next;
                    }
                    arr[count++] = c;
                } catch (NumberFormatException nfe) {
                    addWarning(String.format("containers.txt line %d invalid numeric value: %s", lineNum, line));
                    bad++;
                }
            }
        } catch (IOException e) {
            addWarning("Failed to read containers.txt: " + e.getMessage());
        }
        if (bad > 0) backupBad("containers.txt");

        // Migrate file if legacy format was loaded
        if (migrationNeeded && count > 0) {
            backupFile("containers.txt");
            try { saveContainers(arr, count); } catch (IOException e) { addWarning("Could not migrate containers.txt: " + e.getMessage()); }
            addWarning("containers.txt migrated from legacy 5-field format to 6-field format with backup.");
        }

        outCount[0] = count;
        return arr;
    }

    /**
     * Loads returns from returns.txt.
     * Supports both new 15-field format (with wastageCategory at index 6)
     * and legacy 14-field format.
     * Backs up file to returns.txt.bak if migration is detected.
     */
    public ReturnRecord[] loadReturns(int[] outCount) {
        ReturnRecord[] arr = new ReturnRecord[20];
        int count = 0;
        int bad = 0;
        File f = new File(dataDir + "returns.txt");
        if (!f.exists()) {
            outCount[0] = 0;
            return arr;
        }

        boolean migrationNeeded = false;

        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line;
            int lineNum = 0;
            while ((line = br.readLine()) != null) {
                lineNum++;
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] parts = splitPipe(line);
                if (parts.length < 14) {
                    addWarning(String.format("returns.txt line %d malformed (expected >= 14 fields, got %d): %s",
                            lineNum, parts.length, line));
                    bad++;
                    continue;
                }

                try {
                    String slipId = parts[0].trim();
                    String date = parts[1].trim();
                    String staffId = parts[2].trim();
                    String reason = parts[3].trim();
                    String condition = parts[4].trim();
                    String expiry = parts[5].trim();
                    String wastageCategory;
                    int needles;
                    int pens;
                    boolean attached;
                    String sharpsId;
                    String penBodyId;
                    boolean counselled;
                    String action;
                    boolean aiUsed;

                    if (parts.length >= 15) {
                        // New 15-field schema
                        wastageCategory = parts[6].trim();
                        needles = Integer.parseInt(parts[7].trim());
                        pens = Integer.parseInt(parts[8].trim());
                        attached = parts[9].trim().equalsIgnoreCase("Y");
                        sharpsId = parts[10].trim();
                        penBodyId = parts[11].trim();
                        counselled = parts[12].trim().equalsIgnoreCase("Y");
                        action = parts[13].trim();
                        aiUsed = parts[14].trim().equalsIgnoreCase("Y");
                    } else {
                        // Old 14-field schema (missing wastageCategory)
                        migrationNeeded = true;
                        wastageCategory = ReturnRecord.computeWastageCategory(condition, expiry);
                        needles = Integer.parseInt(parts[6].trim());
                        pens = Integer.parseInt(parts[7].trim());
                        attached = parts[8].trim().equalsIgnoreCase("Y");
                        sharpsId = parts[9].trim();
                        penBodyId = parts[10].trim();
                        counselled = parts[11].trim().equalsIgnoreCase("Y");
                        action = parts[12].trim();
                        aiUsed = parts[13].trim().equalsIgnoreCase("Y");
                    }

                    ReturnRecord rec = new ReturnRecord(slipId, date, staffId, reason, condition, expiry,
                            wastageCategory, needles, pens, attached, sharpsId, penBodyId, counselled, action, aiUsed);

                    if (count == arr.length) {
                        ReturnRecord[] next = new ReturnRecord[arr.length * 2];
                        for (int i = 0; i < arr.length; i++) next[i] = arr[i];
                        arr = next;
                    }
                    arr[count++] = rec;
                } catch (NumberFormatException nfe) {
                    addWarning(String.format("returns.txt line %d numeric parse error: %s", lineNum, line));
                    bad++;
                }
            }
        } catch (IOException e) {
            addWarning("Failed to read returns.txt: " + e.getMessage());
        }
        if (bad > 0) backupBad("returns.txt");

        // Migrate file if legacy format was detected
        if (migrationNeeded && count > 0) {
            backupFile("returns.txt");
            try { saveReturns(arr, count); } catch (IOException e) { addWarning("Could not migrate returns.txt: " + e.getMessage()); }
            addWarning("returns.txt migrated from legacy 14-field format to 15-field format with backup.");
        }

        outCount[0] = count;
        return arr;
    }

    public PickupRecord[] loadPickups(int[] outCount) {
        PickupRecord[] arr = new PickupRecord[10];
        int count = 0;
        int bad = 0;
        File f = new File(dataDir + "pickups.txt");
        if (!f.exists()) {
            outCount[0] = 0;
            return arr;
        }

        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line;
            int lineNum = 0;
            while ((line = br.readLine()) != null) {
                lineNum++;
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] parts = splitPipe(line);
                if (parts.length < 7) {
                    addWarning(String.format("pickups.txt line %d malformed: %s", lineNum, line));
                    bad++;
                    continue;
                }
                try {
                    String manifestId = parts[0].trim();
                    String containerId = parts[1].trim();
                    String type = parts[2].trim();
                    String date = parts[3].trim();
                    String contractor = parts[4].trim();
                    String staffId = parts[5].trim();
                    int items = Integer.parseInt(parts[6].trim());

                    PickupRecord rec = new PickupRecord(manifestId, containerId, type, date, contractor, staffId, items);
                    if (count == arr.length) {
                        PickupRecord[] next = new PickupRecord[arr.length * 2];
                        for (int i = 0; i < arr.length; i++) next[i] = arr[i];
                        arr = next;
                    }
                    arr[count++] = rec;
                } catch (NumberFormatException nfe) {
                    addWarning(String.format("pickups.txt line %d numeric parse error: %s", lineNum, line));
                    bad++;
                }
            }
        } catch (IOException e) {
            addWarning("Failed to read pickups.txt: " + e.getMessage());
        }
        if (bad > 0) backupBad("pickups.txt");

        outCount[0] = count;
        return arr;
    }

    public IncidentRecord[] loadIncidents(int[] outCount) {
        IncidentRecord[] arr = new IncidentRecord[10];
        int count = 0;
        int bad = 0;
        File f = new File(dataDir + "incidents.txt");
        if (!f.exists()) {
            outCount[0] = 0;
            return arr;
        }

        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line;
            int lineNum = 0;
            while ((line = br.readLine()) != null) {
                lineNum++;
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] parts = splitPipe(line);
                if (parts.length < 6) {
                    addWarning(String.format("incidents.txt line %d malformed: %s", lineNum, line));
                    bad++;
                    continue;
                }
                String incidentId = parts[0].trim();
                String date = parts[1].trim();
                String slipId = parts[2].trim();
                String type = parts[3].trim();
                String staffId = parts[4].trim();
                String note = parts[5].trim();

                IncidentRecord rec = new IncidentRecord(incidentId, date, slipId, type, staffId, note);
                if (count == arr.length) {
                    IncidentRecord[] next = new IncidentRecord[arr.length * 2];
                    for (int i = 0; i < arr.length; i++) next[i] = arr[i];
                    arr = next;
                }
                arr[count++] = rec;
            }
        } catch (IOException e) {
            addWarning("Failed to read incidents.txt: " + e.getMessage());
        }
        if (bad > 0) backupBad("incidents.txt");

        outCount[0] = count;
        return arr;
    }

    // =========================================================================
    // SAVERS (IMMEDIATE ATOMIC PERSISTENCE)
    // =========================================================================

    private static String containersText(CollectionContainer[] arr, int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) if (arr[i] != null) sb.append(arr[i].toPipeString()).append(System.lineSeparator());
        return sb.toString();
    }

    private static String returnsText(ReturnRecord[] arr, int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) if (arr[i] != null) sb.append(arr[i].toPipeString()).append(System.lineSeparator());
        return sb.toString();
    }

    private static String pickupsText(PickupRecord[] arr, int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) if (arr[i] != null) sb.append(arr[i].toPipeString()).append(System.lineSeparator());
        return sb.toString();
    }

    private static String incidentsText(IncidentRecord[] arr, int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) if (arr[i] != null) sb.append(arr[i].toPipeString()).append(System.lineSeparator());
        return sb.toString();
    }

    /** Every save below throws IOException when it fails; the files are then as they were. */
    public void saveContainers(CollectionContainer[] arr, int count) throws IOException {
        writeFiles(new String[]{"containers.txt"}, new String[]{containersText(arr, count)});
    }

    public void saveReturns(ReturnRecord[] arr, int count) throws IOException {
        writeFiles(new String[]{"returns.txt"}, new String[]{returnsText(arr, count)});
    }

    public void savePickups(PickupRecord[] arr, int count) throws IOException {
        writeFiles(new String[]{"pickups.txt"}, new String[]{pickupsText(arr, count)});
    }

    public void saveIncidents(IncidentRecord[] arr, int count) throws IOException {
        writeFiles(new String[]{"incidents.txt"}, new String[]{incidentsText(arr, count)});
    }

    /** All four data files together, best effort: a crash or a failed restore between moves can leave a mix of old and new files. */
    public void saveAll(CollectionContainer[] cs, int cc, ReturnRecord[] rs, int rc,
                        IncidentRecord[] is, int ic, PickupRecord[] ps, int pc) throws IOException {
        writeFiles(new String[]{"containers.txt", "returns.txt", "incidents.txt", "pickups.txt"},
                new String[]{containersText(cs, cc), returnsText(rs, rc), incidentsText(is, ic), pickupsText(ps, pc)});
    }

    /** One log line; a "|" or line break in a field would break the pipe-delimited format, so they are replaced. */
    public void appendAiLog(String timestamp, String slipId, String inputSummary, String reply) throws IOException {
        String line = logField(timestamp, " ") + "|" + logField(slipId, " ") + "|" + logField(inputSummary, " ") + "|" + logField(reply, ";;");
        File f = new File(dataDir + "ai_log.txt");
        String old = f.isFile() ? new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8) : "";
        if (!old.isEmpty() && !old.endsWith("\n")) old += System.lineSeparator();
        writeFiles(new String[]{"ai_log.txt"}, new String[]{old + line + System.lineSeparator()});
    }

    private static boolean endsWithNewline(Path p) throws IOException {
        try (java.io.RandomAccessFile r = new java.io.RandomAccessFile(p.toFile(), "r")) {
            r.seek(r.length() - 1);
            return r.read() == 10;
        }
    }

    private static String logField(String s, String lineBreak) {
        return s == null ? "" : s.replace("\r", "").replace("\n", lineBreak).replace('|', '/');
    }

    // =========================================================================
    // AI LOG RETRIEVAL (PAGED ARRAY ACCESS WITHOUT SYSTEM.OUT)
    // =========================================================================

    public static class AiLogEntry {
        public final String timestamp;
        public final String slipId;
        public final String summary;
        public final String reply;

        public AiLogEntry(String timestamp, String slipId, String summary, String reply) {
            this.timestamp = timestamp;
            this.slipId = slipId;
            this.summary = summary;
            this.reply = reply;
        }
    }

    public AiLogEntry[] loadAiLogs(int[] outCount) {
        AiLogEntry[] arr = new AiLogEntry[20];
        int count = 0;
        File f = new File(dataDir + "ai_log.txt");
        if (!f.exists()) {
            outCount[0] = 0;
            return arr;
        }

        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] parts = splitPipe(line);
                if (parts.length >= 4) {
                    String time = parts[0].trim();
                    String slip = parts[1].trim();
                    String sum = parts[2].trim();
                    String rep = parts[3].trim().replace(";;", "\n");
                    AiLogEntry entry = new AiLogEntry(time, slip, sum, rep);
                    if (count == arr.length) {
                        AiLogEntry[] next = new AiLogEntry[arr.length * 2];
                        for (int i = 0; i < arr.length; i++) next[i] = arr[i];
                        arr = next;
                    }
                    arr[count++] = entry;
                }
            }
        } catch (IOException e) {
            addWarning("Could not read ai_log.txt: " + e.getMessage());
        }

        outCount[0] = count;
        return arr;
    }

    // =========================================================================
    // INSTRUCTION FILE READER
    // =========================================================================

    public String readInstructionFile(String langCode) {
        String fileName = "instructions_" + langCode.toLowerCase() + ".txt";
        File f = new File(dataDir + fileName);
        if (!f.exists()) {
            f = new File(fileName);
        }
        if (!f.exists()) {
            return "[NOTICE] Patient instructional placard for (" + langCode.toUpperCase() + ") is unavailable.";
        }

        StringBuilder sb = new StringBuilder();
        // UTF-8, so Malay, Chinese and Tamil text reads the same on every computer
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append("\n");
            }
        } catch (IOException e) {
            return "[ERROR] Could not read instruction file: " + e.getMessage();
        }
        return sb.toString();
    }

    // =========================================================================
    // CONSOLIDATION EXPORT / IMPORT
    // =========================================================================

    /**
     * Exports records for a specific branch and month into reports/ folder.
     * Line 1 format: BRANCH|MONTH|RECORD_COUNT
     */
    public String exportConsolidation(String targetMonth, ReturnRecord[] records, int totalRecords,
                                      String branchId) throws IOException {
        String safeMonth = targetMonth.replace("-", "");
        String filename = "export_" + branchId + "_" + safeMonth + ".txt";
        String targetPath = reportsDir + filename;
        exportConsolidation(targetMonth, records, totalRecords, branchId, targetPath);
        return targetPath;
    }

    public void exportConsolidation(String targetMonth, ReturnRecord[] records, int totalRecords,
                                    String branchId, String targetPath) throws IOException {
        int matchingCount = 0;
        for (int i = 0; i < totalRecords; i++) {
            if (records[i] == null) continue;
            if ("ALL".equalsIgnoreCase(targetMonth) || records[i].getDate().startsWith(targetMonth)) {
                matchingCount++;
            }
        }

        StringBuilder sb = new StringBuilder(branchId + "|" + targetMonth + "|" + matchingCount + System.lineSeparator());
        for (int i = 0; i < totalRecords; i++) {
            ReturnRecord r = records[i];
            if (r == null) continue;
            if ("ALL".equalsIgnoreCase(targetMonth) || r.getDate().startsWith(targetMonth)) {
                sb.append(r.toPipeString()).append(System.lineSeparator());
            }
        }
        writeTextAtomic(targetPath, sb.toString());
    }

    public static class ConsolidationImportResult {
        public ReturnRecord[] importedRecords;
        public int importedCount;
        public int skippedMalformedCount;
        public int skippedDuplicateCount;
        public String originBranch;
        public String targetMonth;
        public int declaredCount;
        public String[] errorLog;
        public int errorCount;
    }

    /**
     * Imports an external branch export file, validating header, line counts, field counts,
     * and skipping duplicates against existing local returns.
     */
    public ConsolidationImportResult importConsolidation(String sourcePath, ReturnRecord[] existingReturns, int existingCount) throws IOException {
        File f = new File(sourcePath);
        if (!f.exists()) {
            throw new IOException("Consolidation file not found: " + sourcePath);
        }

        ConsolidationImportResult result = new ConsolidationImportResult();
        result.importedRecords = new ReturnRecord[20];
        result.errorLog = new String[20];

        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String header = br.readLine();
            if (header == null) {
                throw new IOException("Empty consolidation export file.");
            }
            String[] headerParts = splitPipe(header);
            if (headerParts.length < 3) {
                throw new IOException("Invalid consolidation header (expected BRANCH|MONTH|RECORD_COUNT): " + header);
            }

            result.originBranch = headerParts[0].trim();
            result.targetMonth = headerParts[1].trim();
            try {
                result.declaredCount = Integer.parseInt(headerParts[2].trim());
            } catch (NumberFormatException e) {
                throw new IOException("Header RECORD_COUNT is not an integer: " + headerParts[2]);
            }

            String line;
            int lineIndex = 1;
            int actualDataLines = 0;

            while ((line = br.readLine()) != null) {
                lineIndex++;
                line = line.trim();
                if (line.isEmpty()) continue;
                actualDataLines++;

                String[] parts = splitPipe(line);
                if (parts.length < 14) {
                    result.skippedMalformedCount++;
                    addImportError(result, "Line " + lineIndex + ": Insufficient fields (" + parts.length + ")");
                    continue;
                }

                try {
                    String slipId = parts[0].trim();
                    String date = parts[1].trim();
                    String staffId = parts[2].trim();
                    String reason = parts[3].trim();
                    String condition = parts[4].trim();
                    String expiry = parts[5].trim();
                    String wastageCategory;
                    int needles;
                    int pens;
                    boolean attached;
                    String sharpsId;
                    String penBodyId;
                    boolean counselled;
                    String action;
                    boolean aiUsed;

                    if (parts.length >= 15) {
                        wastageCategory = parts[6].trim();
                        needles = Integer.parseInt(parts[7].trim());
                        pens = Integer.parseInt(parts[8].trim());
                        attached = parts[9].trim().equalsIgnoreCase("Y");
                        sharpsId = parts[10].trim();
                        penBodyId = parts[11].trim();
                        counselled = parts[12].trim().equalsIgnoreCase("Y");
                        action = parts[13].trim();
                        aiUsed = parts[14].trim().equalsIgnoreCase("Y");
                    } else {
                        wastageCategory = ReturnRecord.computeWastageCategory(condition, expiry);
                        needles = Integer.parseInt(parts[6].trim());
                        pens = Integer.parseInt(parts[7].trim());
                        attached = parts[8].trim().equalsIgnoreCase("Y");
                        sharpsId = parts[9].trim();
                        penBodyId = parts[10].trim();
                        counselled = parts[11].trim().equalsIgnoreCase("Y");
                        action = parts[12].trim();
                        aiUsed = parts[13].trim().equalsIgnoreCase("Y");
                    }

                    // Check for duplicate slipId in existing returns or imported list
                    boolean duplicate = false;
                    for (int k = 0; k < existingCount; k++) {
                        if (existingReturns[k] != null && existingReturns[k].getSlipId().equalsIgnoreCase(slipId)) {
                            duplicate = true;
                            break;
                        }
                    }
                    if (!duplicate) {
                        for (int k = 0; k < result.importedCount; k++) {
                            if (result.importedRecords[k].getSlipId().equalsIgnoreCase(slipId)) {
                                duplicate = true;
                                break;
                            }
                        }
                    }

                    if (duplicate) {
                        result.skippedDuplicateCount++;
                        addImportError(result, "Line " + lineIndex + ": Duplicate Slip ID ignored (" + slipId + ")");
                        continue;
                    }

                    ReturnRecord rec = new ReturnRecord(slipId, date, staffId, reason, condition, expiry,
                            wastageCategory, needles, pens, attached, sharpsId, penBodyId, counselled, action, aiUsed);

                    if (result.importedCount == result.importedRecords.length) {
                        ReturnRecord[] next = new ReturnRecord[result.importedRecords.length * 2];
                        for (int i = 0; i < result.importedRecords.length; i++) next[i] = result.importedRecords[i];
                        result.importedRecords = next;
                    }
                    result.importedRecords[result.importedCount++] = rec;

                } catch (Exception ex) {
                    result.skippedMalformedCount++;
                    addImportError(result, "Line " + lineIndex + ": Parse failure: " + ex.getMessage());
                }
            }

            if (actualDataLines != result.declaredCount) {
                addImportError(result, "Header count mismatch: declared " + result.declaredCount + ", found " + actualDataLines);
            }
        }

        return result;
    }

    private void addImportError(ConsolidationImportResult res, String err) {
        if (res.errorCount == res.errorLog.length) {
            String[] next = new String[res.errorLog.length * 2];
            for (int i = 0; i < res.errorLog.length; i++) next[i] = res.errorLog[i];
            res.errorLog = next;
        }
        res.errorLog[res.errorCount++] = err;
    }

    /**
     * Backward-compatible overload for test suite.
     */
    public ReturnRecord[] importConsolidation(String sourcePath, int[] outValidCount) throws IOException {
        ConsolidationImportResult res = importConsolidation(sourcePath, new ReturnRecord[0], 0);
        outValidCount[0] = res.importedCount;
        return res.importedRecords;
    }

    // =========================================================================
    // SYSTEM INTEGRITY (COUNTS FOR ADMIN AUDIT)
    // =========================================================================

    public int countLines(String filename) {
        File f = new File(dataDir + filename);
        if (!f.exists()) return 0;
        int count = 0;
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) count++;
            }
        } catch (IOException ignored) {}
        return count;
    }

    public String[] getDataFileIntegritySummary() {
        String[] files = new String[]{"users.txt", "containers.txt", "returns.txt", "pickups.txt", "incidents.txt", "ai_log.txt"};
        String[] summary = new String[files.length];
        for (int i = 0; i < files.length; i++) {
            File f = new File(dataDir + files[i]);
            long bytes = f.exists() ? f.length() : 0;
            int lines = countLines(files[i]);
            summary[i] = String.format("%-16s | %5d records | %6d bytes | Status: %s",
                    files[i], lines, bytes, (f.exists() ? "ONLINE" : "MISSING"));
        }
        return summary;
    }

    // =========================================================================
    // STRING UTILITIES
    // =========================================================================

    public static String[] splitPipe(String line) {
        if (line == null) return new String[0];
        int count = 1;
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) == '|') count++;
        }
        String[] result = new String[count];
        int itemIndex = 0;
        int start = 0;
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) == '|') {
                result[itemIndex++] = line.substring(start, i);
                start = i + 1;
            }
        }
        result[itemIndex] = line.substring(start);
        return result;
    }

    // =========================================================================
    // PENDING VISITS (data/pending.txt)
    // First line:  COUNTER|date|lastNumber   Then one line per group (see PendingReturn).
    // Numbers restart at V-001 each day and are never reused within a day, even after a cancel.
    // Visits from an earlier day are deleted the first time the file is used on a new day.
    // =========================================================================

    public static final int MAX_PENDING = 50;
    private static final Object PENDING_LOCK = new Object();

    /** What one read of pending.txt found. */
    private static class PendingFile {
        int lastNumber = 0;
        PendingReturn[] visits = new PendingReturn[MAX_PENDING + 1];
        int count = 0;
        boolean changed = false;   // old visits dropped or counter reset: the file should be rewritten
        boolean readFailed = false; // the file exists but could not be read: never overwrite it
    }

    /** Reads the file for today. Bad lines are skipped, counted and warned about; the file is backed up once first. */
    private PendingFile readPending(String today) {
        PendingFile pf = new PendingFile();
        File f = new File(dataDir + "pending.txt");
        if (!f.exists()) return pf;
        String counterDate = "";
        String[] lines = new String[400];
        int n = 0;
        int skipped = 0;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                if (line.startsWith("COUNTER|")) {
                    String[] c = splitPipe(line);
                    try {
                        if (c.length != 3) throw new NumberFormatException();
                        counterDate = c[1];
                        pf.lastNumber = Integer.parseInt(c[2]);
                    } catch (NumberFormatException e) { skipped++; }
                    continue;
                }
                if (n == lines.length) lines = java.util.Arrays.copyOf(lines, n * 2);
                lines[n++] = line;
            }
        } catch (IOException e) {
            addWarning("Could not read pending.txt: " + e.getMessage());
            pf.readFailed = true;
            return pf;
        }
        // group the lines by visit number (same visit lines sit together, but do not rely on it)
        boolean[] used = new boolean[n];
        for (int i = 0; i < n; i++) {
            if (used[i]) continue;
            String[] first = splitPipe(lines[i]);
            String no = first.length > 0 ? first[0] : "";
            String[] mine = new String[PendingReturn.MAX_GROUPS + 1];
            int m = 0;
            for (int j = i; j < n; j++) {
                if (used[j]) continue;
                String[] fj = splitPipe(lines[j]);
                if (fj.length > 0 && fj[0].equals(no) && m < mine.length) { mine[m++] = lines[j]; used[j] = true; }
            }
            PendingReturn p = PendingReturn.fromLines(mine, m);
            if (p != null) {
                try { p.validate(java.time.LocalDate.parse(p.getDate())); }
                catch (java.time.format.DateTimeParseException | ValidationException e) { p = null; }
            }
            if (p == null) { skipped += m; continue; }
            if (!today.equals(p.getDate())) { pf.changed = true; continue; } // earlier day: deleted
            if (pf.count < pf.visits.length) pf.visits[pf.count++] = p;
        }
        if (!today.equals(counterDate)) {
            if (pf.lastNumber != 0) pf.changed = true;
            pf.lastNumber = 0; // new day: numbers restart
        }
        // a lost or bad counter line must never let a waiting visit's number be given out again
        for (int i = 0; i < pf.count; i++) {
            String no = pf.visits[i].getVisitNo();
            try {
                int num = no.startsWith("V-") ? Integer.parseInt(no.substring(2)) : 0;
                if (num > pf.lastNumber) { pf.lastNumber = num; pf.changed = true; }
            } catch (NumberFormatException e) { /* not a V-number: nothing to protect */ }
        }
        if (skipped > 0) {
            addWarning("pending.txt: skipped " + skipped + " line(s) that cannot be read (a backup is kept as pending.txt.bak).");
            File bak = new File(dataDir + "pending.txt.bak");
            if (!bak.exists()) {
                try { java.nio.file.Files.copy(f.toPath(), bak.toPath()); } catch (IOException e) { addWarning("Could not back up pending.txt: " + e.getMessage()); }
            }
            pf.changed = true;
        }
        if (pf.changed) writePending(pf, today);
        return pf;
    }

    private boolean writePending(PendingFile pf, String today) {
        if (pf.readFailed) return false; // writing now would wipe the visits we could not read
        String[] lines = new String[1 + pf.count * PendingReturn.MAX_GROUPS];
        int n = 0;
        lines[n++] = "COUNTER|" + today + "|" + pf.lastNumber;
        for (int i = 0; i < pf.count; i++) {
            String[] vl = pf.visits[i].toLines();
            for (int k = 0; k < vl.length; k++) lines[n++] = vl[k];
        }
        return writeAtomic("pending.txt", java.util.Arrays.copyOf(lines, n));
    }

    /** Today's pending visits, oldest first. Earlier days are deleted on the way. */
    public PendingReturn[] loadPending(int[] outCount, String today) {
        synchronized (PENDING_LOCK) {
            PendingFile pf = readPending(today);
            outCount[0] = pf.count;
            return java.util.Arrays.copyOf(pf.visits, pf.count);
        }
    }

    /**
     * Checks and saves a new pending visit and returns its number, e.g. "V-014".
     * ValidationException code "full" when 50 visits are already waiting, and code "server" if the
     * save fails; in both cases nothing is saved and no number is given out.
     */
    public String addPending(PendingReturn p, String today) throws ValidationException {
        p.validate(java.time.LocalDate.parse(today));
        synchronized (PENDING_LOCK) {
            PendingFile pf = readPending(today);
            if (pf.count >= MAX_PENDING) throw new ValidationException("full", "Please see the pharmacist.");
            int number = pf.lastNumber + 1;
            String no = String.format("V-%03d", number);
            p.setVisit(no, today);
            pf.visits[pf.count++] = p;
            pf.lastNumber = number;
            if (!writePending(pf, today)) throw new ValidationException("server", "Please see the pharmacist.");
            return no;
        }
    }

    public PendingReturn findPending(String visitNo, String today) {
        synchronized (PENDING_LOCK) {
            PendingFile pf = readPending(today);
            for (int i = 0; i < pf.count; i++) if (pf.visits[i].getVisitNo().equalsIgnoreCase(visitNo)) return pf.visits[i];
            return null;
        }
    }

    /** Deletes a pending visit (cancel, or after it is completed). False if there is no such visit. */
    public boolean removePending(String visitNo, String today) {
        synchronized (PENDING_LOCK) {
            PendingFile pf = readPending(today);
            int at = -1;
            for (int i = 0; i < pf.count; i++) if (pf.visits[i].getVisitNo().equalsIgnoreCase(visitNo)) at = i;
            if (at < 0) return false;
            for (int i = at; i < pf.count - 1; i++) pf.visits[i] = pf.visits[i + 1];
            pf.visits[--pf.count] = null;
            return writePending(pf, today);
        }
    }

    /** The pharmacist's corrected version of a visit replaces the saved one. */
    public void replacePending(PendingReturn changed, String today) throws ValidationException {
        changed.validate(java.time.LocalDate.parse(today));
        synchronized (PENDING_LOCK) {
            PendingFile pf = readPending(today);
            if (pf.readFailed) throw new ValidationException("server", "Could not save. Nothing was changed.");
            int at = -1;
            for (int i = 0; i < pf.count; i++) if (pf.visits[i].getVisitNo().equalsIgnoreCase(changed.getVisitNo())) at = i;
            if (at < 0) throw new ValidationException("No pending visit found.");
            pf.visits[at] = changed;
            if (!writePending(pf, today)) throw new ValidationException("server", "Could not save. Nothing was changed.");
        }
    }

    /**
     * Takes one group out of a visit once its return has been saved, and subtracts the loose needles that
     * were recorded on that return (0 when the group had a needle attached: they wait for the next group).
     * A needle-only visit, or one with nothing left, is deleted; loose needles left after the last group
     * keep the visit as a needle-only visit. False if the visit or group is not found or the save fails.
     */
    public boolean consumePendingGroup(String visitNo, int groupIndex, int needlesRecorded, String today) {
        synchronized (PENDING_LOCK) {
            PendingFile pf = readPending(today);
            int at = -1;
            for (int i = 0; i < pf.count; i++) if (pf.visits[i].getVisitNo().equalsIgnoreCase(visitNo)) at = i;
            if (at < 0) return false;
            PendingReturn p = pf.visits[at];
            if (groupIndex < 0 || (groupIndex >= p.getGroupCount() && !p.isNeedleOnly())) return false;
            boolean wasNeedleOnly = p.isNeedleOnly();
            p.removeGroup(groupIndex);
            p.setLooseNeedles(Math.max(0, p.getLooseNeedles() - needlesRecorded));
            if (wasNeedleOnly || (p.getGroupCount() == 0 && p.getLooseNeedles() == 0)) {
                for (int i = at; i < pf.count - 1; i++) pf.visits[i] = pf.visits[i + 1];
                pf.visits[--pf.count] = null;
            }
            return writePending(pf, today);
        }
    }

    /** pending.txt save: true when written, false (with a warning) when not. */
    private boolean writeAtomic(String name, String[] lines) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.length; i++) sb.append(lines[i]).append(System.lineSeparator());
        try {
            writeFiles(new String[]{name}, new String[]{sb.toString()});
            return true;
        } catch (IOException e) {
            addWarning("Failed to save " + name + ": " + e.getMessage());
            return false;
        }
    }

    /**
     * Writes every file to a temp file first, then moves them into place. If any step fails the
     * files already moved are put back, the temp files are removed and the exception is thrown.
     */
    private void writeFiles(String[] names, String[] texts) throws IOException {
        int n = names.length;
        Path[] dst = new Path[n];
        Path[] tmp = new Path[n];
        byte[][] old = new byte[n][];
        boolean[] moved = new boolean[n];
        try {
            for (int i = 0; i < n; i++) {
                dst[i] = new File(dataDir + names[i]).toPath();
                tmp[i] = new File(dataDir + names[i] + ".tmp").toPath();
                Files.write(tmp[i], texts[i].getBytes(StandardCharsets.UTF_8));
            }
            for (int i = 0; i < n; i++) if (Files.isRegularFile(dst[i])) old[i] = Files.readAllBytes(dst[i]);
            for (int i = 0; i < n; i++) { moveOver(tmp[i], dst[i]); moved[i] = true; }
        } catch (IOException e) {
            for (int i = 0; i < n; i++) {
                try {
                    if (moved[i]) {
                        if (old[i] != null) writeBytesAtomic(dst[i], old[i]);
                        else Files.deleteIfExists(dst[i]);
                    }
                } catch (IOException restoreFailed) {
                    addWarning("Could not restore " + names[i] + " after a failed save: " + restoreFailed.getMessage());
                }
                try { if (tmp[i] != null) Files.deleteIfExists(tmp[i]); } catch (IOException ignored) { }
            }
            throw e;
        }
    }

    /** Writes text to any path through a temp file (reports, exports). */
    public static void writeTextAtomic(String path, String text) throws IOException {
        writeBytesAtomic(new File(path).toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private static void writeBytesAtomic(Path dst, byte[] data) throws IOException {
        Path tmp = dst.resolveSibling(dst.getFileName() + ".tmp");
        try {
            Files.write(tmp, data);
            moveOver(tmp, dst);
        } catch (IOException e) {
            try { Files.deleteIfExists(tmp); } catch (IOException ignored) { }
            throw e;
        }
    }

    /** Windows can refuse the move while an antivirus scan or editor holds the target: retry briefly. */
    private static void moveOver(Path t, Path d) throws IOException {
        for (int attempt = 1; ; attempt++) {
            try {
                try {
                    Files.move(t, d, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                            java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                    Files.move(t, d, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                return;
            } catch (IOException e) {
                if (attempt >= 4) throw e;
                try { Thread.sleep(150); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); throw e; }
            }
        }
    }

    public String getDataDir() { return dataDir; }
    public String getReportsDir() { return reportsDir; }
}
