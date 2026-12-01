package penreturn;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;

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
        if (warning == null) return;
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

        try (BufferedReader reader = new BufferedReader(new FileReader(src));
             PrintWriter writer = new PrintWriter(new FileWriter(bak))) {
            String line;
            while ((line = reader.readLine()) != null) {
                writer.println(line);
            }
            return true;
        } catch (IOException e) {
            addWarning("[BACKUP ERROR] Failed to create backup for " + relativePath + ": " + e.getMessage());
            return false;
        }
    }

    // =========================================================================
    // LOADERS (WITH BACKWARD COMPATIBILITY & MALFORMED LINE TOLERANCE)
    // =========================================================================

    public Staff[] loadUsers(int[] outCount) {
        Staff[] arr = new Staff[10];
        int count = 0;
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
                }
            }
        } catch (IOException e) {
            addWarning("Failed to read containers.txt: " + e.getMessage());
        }

        // Migrate file if legacy format was loaded
        if (migrationNeeded && count > 0) {
            backupFile("containers.txt");
            saveContainers(arr, count);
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
                }
            }
        } catch (IOException e) {
            addWarning("Failed to read returns.txt: " + e.getMessage());
        }

        // Migrate file if legacy format was detected
        if (migrationNeeded && count > 0) {
            backupFile("returns.txt");
            saveReturns(arr, count);
            addWarning("returns.txt migrated from legacy 14-field format to 15-field format with backup.");
        }

        outCount[0] = count;
        return arr;
    }

    public PickupRecord[] loadPickups(int[] outCount) {
        PickupRecord[] arr = new PickupRecord[10];
        int count = 0;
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
                }
            }
        } catch (IOException e) {
            addWarning("Failed to read pickups.txt: " + e.getMessage());
        }

        outCount[0] = count;
        return arr;
    }

    public IncidentRecord[] loadIncidents(int[] outCount) {
        IncidentRecord[] arr = new IncidentRecord[10];
        int count = 0;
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

        outCount[0] = count;
        return arr;
    }

    // =========================================================================
    // SAVERS (IMMEDIATE ATOMIC PERSISTENCE)
    // =========================================================================

    public void saveContainers(CollectionContainer[] arr, int count) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(dataDir + "containers.txt"))) {
            for (int i = 0; i < count; i++) {
                if (arr[i] != null) {
                    pw.println(arr[i].toPipeString());
                }
            }
        } catch (IOException e) {
            addWarning("Failed to save containers.txt: " + e.getMessage());
        }
    }

    public void saveReturns(ReturnRecord[] arr, int count) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(dataDir + "returns.txt"))) {
            for (int i = 0; i < count; i++) {
                if (arr[i] != null) {
                    pw.println(arr[i].toPipeString());
                }
            }
        } catch (IOException e) {
            addWarning("Failed to save returns.txt: " + e.getMessage());
        }
    }

    public void savePickups(PickupRecord[] arr, int count) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(dataDir + "pickups.txt"))) {
            for (int i = 0; i < count; i++) {
                if (arr[i] != null) {
                    pw.println(arr[i].toPipeString());
                }
            }
        } catch (IOException e) {
            addWarning("Failed to save pickups.txt: " + e.getMessage());
        }
    }

    public void saveIncidents(IncidentRecord[] arr, int count) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(dataDir + "incidents.txt"))) {
            for (int i = 0; i < count; i++) {
                if (arr[i] != null) {
                    pw.println(arr[i].toPipeString());
                }
            }
        } catch (IOException e) {
            addWarning("Failed to save incidents.txt: " + e.getMessage());
        }
    }

    public void appendAiLog(String timestamp, String slipId, String inputSummary, String reply) {
        String cleanReply = reply != null ? reply.replace("\r", "").replace("\n", ";;") : "";
        String cleanSummary = inputSummary != null ? inputSummary.replace("\r", "").replace("\n", " ") : "";
        try (PrintWriter pw = new PrintWriter(new FileWriter(dataDir + "ai_log.txt", true))) {
            pw.println(timestamp + "|" + slipId + "|" + cleanSummary + "|" + cleanReply);
        } catch (IOException e) {
            addWarning("Could not append to ai_log.txt: " + e.getMessage());
        }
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
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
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

        try (PrintWriter pw = new PrintWriter(new FileWriter(targetPath))) {
            pw.println(branchId + "|" + targetMonth + "|" + matchingCount);
            for (int i = 0; i < totalRecords; i++) {
                ReturnRecord r = records[i];
                if (r == null) continue;
                if ("ALL".equalsIgnoreCase(targetMonth) || r.getDate().startsWith(targetMonth)) {
                    pw.println(r.toPipeString());
                }
            }
        }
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
    // PATIENT CHECK-INS (submitted from the patient web app)
    // =========================================================================

    /** Shared lock: the web server thread and the staff window both touch this file. */
    private static final Object CHECKIN_LOCK = new Object();

    public PatientCheckIn[] loadCheckIns(int[] outCount) {
        PatientCheckIn[] arr = new PatientCheckIn[16];
        int count = 0;
        synchronized (CHECKIN_LOCK) {
            File f = new File(dataDir + "patient_checkins.txt");
            if (f.exists()) {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        if (line.trim().isEmpty()) continue;
                        PatientCheckIn c = PatientCheckIn.fromPipe(line);
                        if (c == null) {
                            addWarning("Skipped malformed line in patient_checkins.txt");
                            continue;
                        }
                        if (count == arr.length) {
                            PatientCheckIn[] bigger = new PatientCheckIn[arr.length * 2];
                            for (int i = 0; i < count; i++) bigger[i] = arr[i];
                            arr = bigger;
                        }
                        arr[count++] = c;
                    }
                } catch (IOException e) {
                    addWarning("Could not read patient_checkins.txt: " + e.getMessage());
                }
            }
        }
        outCount[0] = count;
        return arr;
    }

    public void appendCheckIn(PatientCheckIn c) throws IOException {
        synchronized (CHECKIN_LOCK) {
            try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(
                    new FileOutputStream(dataDir + "patient_checkins.txt", true), "UTF-8"))) {
                pw.println(c.toPipeString());
            }
        }
    }

    /**
     * Rewrites one check-in in place (status change). Re-reads the file first so
     * check-ins that arrived from the web app in the meantime are not lost.
     */
    public boolean updateCheckIn(PatientCheckIn changed) {
        synchronized (CHECKIN_LOCK) {
            int[] n = new int[1];
            PatientCheckIn[] all = loadCheckIns(n);
            if (!allLinesReadable("patient_checkins.txt", n[0])) return false;
            String[] lines = new String[n[0]];
            for (int i = 0; i < n[0]; i++) {
                PatientCheckIn c = all[i];
                if (c.getCheckInId().equals(changed.getCheckInId())) {
                    // Keep follow-up edits made since the caller loaded this record.
                    changed.setFollowUps(c.getQaSrc(), c.getFollowUps());
                    c = changed;
                }
                lines[i] = c.toPipeString();
            }
            return writeAtomic("patient_checkins.txt", lines);
        }
    }

    /** Staff correction of one follow-up answer; the patient's original answer is kept. Returns false if not found. */
    public boolean updateFollowUpAnswer(String checkInId, int index, String staffAnswer, String editedBy) {
        synchronized (CHECKIN_LOCK) {
            int[] n = new int[1];
            PatientCheckIn[] all = loadCheckIns(n);
            if (!allLinesReadable("patient_checkins.txt", n[0])) return false;
            boolean found = false;
            String[] lines = new String[n[0]];
            for (int i = 0; i < n[0]; i++) {
                PatientCheckIn c = all[i];
                if (c.getCheckInId().equals(checkInId) && index >= 0 && index < c.getFollowUps().length) {
                    PatientCheckIn.FollowUp f = c.getFollowUps()[index];
                    String a = staffAnswer == null ? "" : staffAnswer.trim();
                    if (a.length() > 200) a = a.substring(0, 200);
                    f.staffAnswer = a;
                    f.editedBy = editedBy == null ? "" : editedBy;
                    f.editedAt = java.time.LocalDateTime.now().withNano(0).format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME);
                    found = true;
                }
                lines[i] = c.toPipeString();
            }
            return found && writeAtomic("patient_checkins.txt", lines);
        }
    }

    /**
     * A whole-file rewrite would silently drop any line that failed to parse (hand-edited, damaged).
     * Refuse to rewrite unless every non-empty line was loaded.
     */
    private boolean allLinesReadable(String name, int loaded) {
        int lines = 0;
        File f = new File(dataDir + name);
        if (f.exists()) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"))) {
                String line;
                while ((line = br.readLine()) != null) if (!line.trim().isEmpty()) lines++;
            } catch (IOException e) {
                addWarning("Could not read " + name + ": " + e.getMessage());
                return false;
            }
        }
        if (lines == loaded) return true;
        addWarning(name + " has " + (lines - loaded) + " line(s) that cannot be read. Not saving, so nothing is lost: fix or remove those lines first.");
        return false;
    }

    public PatientCheckIn findCheckIn(String id) {
        int[] n = new int[1];
        PatientCheckIn[] all = loadCheckIns(n);
        for (int i = 0; i < n[0]; i++) if (all[i].getCheckInId().equals(id)) return all[i];
        return null;
    }

    /** Writes the lines to a temp file then moves it over the target, so a crash never leaves half a file. */
    private boolean writeAtomic(String name, String[] lines) {
        File target = new File(dataDir + name);
        File tmp = new File(dataDir + name + ".tmp");
        try {
            try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(new FileOutputStream(tmp), "UTF-8"))) {
                for (int i = 0; i < lines.length; i++) pw.println(lines[i]);
                pw.flush();
                if (pw.checkError()) throw new IOException("write error");
            }
            java.nio.file.Path t = tmp.toPath(), d = target.toPath();
            // Windows can refuse the move while an antivirus scan or editor holds the target: retry briefly.
            for (int attempt = 1; ; attempt++) {
                try {
                    try {
                        java.nio.file.Files.move(t, d, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                                java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                    } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                        java.nio.file.Files.move(t, d, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                    return true;
                } catch (IOException e) {
                    if (attempt >= 4) throw e;
                    try { Thread.sleep(150); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); throw e; }
                }
            }
        } catch (IOException e) {
            addWarning("Failed to save " + name + ": " + e.getMessage());
            return false;
        }
    }

    // =========================================================================
    // FOLLOW-UP QUESTION BANK (data/followup_questions.txt)
    // =========================================================================

    private static final Object FOLLOWUP_LOCK = new Object();
    private volatile boolean bankDamaged; // last load skipped a line or failed to read: saving would lose data

    /** Loads the bank; seeds the 3 DEFAULT questions the first time (file missing). */
    public FollowUpBank[] loadFollowUps() {
        synchronized (FOLLOWUP_LOCK) {
            FollowUpBank[] list = new FollowUpBank[16]; // plain array + counter, no Collections
            int count = 0;
            bankDamaged = false;
            File f = new File(dataDir + "followup_questions.txt");
            if (!f.exists()) {
                FollowUpBank[] seed = FollowUpBank.seed();
                saveFollowUps(seed);
                return seed;
            }
            try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (line.trim().isEmpty()) continue;
                    FollowUpBank b = FollowUpBank.fromPipe(line);
                    if (b == null) { bankDamaged = true; addWarning("Skipped malformed line in followup_questions.txt"); }
                    else {
                        if (count == list.length) list = java.util.Arrays.copyOf(list, count * 2);
                        list[count++] = b;
                    }
                }
            } catch (IOException e) {
                bankDamaged = true;
                addWarning("Could not read followup_questions.txt: " + e.getMessage());
            }
            return java.util.Arrays.copyOf(list, count);
        }
    }

    public boolean saveFollowUps(FollowUpBank[] all) {
        synchronized (FOLLOWUP_LOCK) {
            if (bankDamaged) {
                addWarning("followup_questions.txt has lines that cannot be read. Not saving, so nothing is lost: fix or remove those lines first.");
                return false;
            }
            String[] lines = new String[all.length];
            for (int i = 0; i < all.length; i++) lines[i] = all[i].toPipeString();
            return writeAtomic("followup_questions.txt", lines);
        }
    }

    /** Next check-in number for today, e.g. P-20261124-007. */
    public String nextCheckInId(String yyyymmdd) {
        synchronized (CHECKIN_LOCK) {
            int[] n = new int[1];
            PatientCheckIn[] all = loadCheckIns(n);
            int max = 0;
            String prefix = "P-" + yyyymmdd + "-";
            for (int i = 0; i < n[0]; i++) {
                String id = all[i].getCheckInId();
                if (id.startsWith(prefix)) {
                    try {
                        int v = Integer.parseInt(id.substring(prefix.length()));
                        if (v > max) max = v;
                    } catch (NumberFormatException ignored) { }
                }
            }
            String num = String.valueOf(max + 1);
            while (num.length() < 3) num = "0" + num;
            return prefix + num;
        }
    }

    public Object getCheckInLock() { return CHECKIN_LOCK; }

    public String getDataDir() { return dataDir; }
    public String getReportsDir() { return reportsDir; }
}
