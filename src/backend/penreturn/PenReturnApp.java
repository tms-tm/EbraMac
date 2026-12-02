package penreturn;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Central domain controller managing state, business rules, container allocations,
 * and persistence.
 *
 * Implements strict Architecture Rule:
 * Contains ZERO Scanner and ZERO System.out calls (Logic/UI separation rule).
 * All UI interaction occurs within ConsoleUI and its presentation helpers.
 */
public class PenReturnApp {
    // Fixed maximum for each plain-array store; adding past it throws ContainerFullException.
    public static final int MAX_RETURNS = 10000;
    public static final int MAX_PICKUPS = 2000;
    public static final int MAX_INCIDENTS = 2000;
    public static final int MAX_CONTAINERS = 500;

    private final FileManager fileManager;
    private final AIHelper aiHelper;

    // Plain arrays grown via manual copy loops
    private Staff[] staffList;
    private int staffCount;

    private CollectionContainer[] containers;
    private int containerCount;

    private ReturnRecord[] returns;
    private int returnCount;

    private PickupRecord[] pickups;
    private int pickupCount;

    private IncidentRecord[] incidents;
    private int incidentCount;

    // Cached configuration
    private final String branchId;
    private final double costPerPen;
    private final String penBodyStream;
    private final int maxStorageDays;

    public PenReturnApp() {
        this(new FileManager());
    }

    /** For tests: uses the given file manager (and so its data folder). */
    PenReturnApp(FileManager fileManager) {
        this.fileManager = fileManager;

        this.branchId = fileManager.getConfig("BRANCH_ID", "B101");
        double parsedCost = 18.50;
        try {
            parsedCost = Double.parseDouble(fileManager.getConfig("COST_PER_PEN", "18.50"));
        } catch (NumberFormatException ignored) {}
        this.costPerPen = parsedCost;

        this.penBodyStream = fileManager.getConfig("PENBODY_STREAM", "PHARMACEUTICAL_PLASTIC_RECYCLING");
        int parsedDays = 30;
        try {
            parsedDays = Integer.parseInt(fileManager.getConfig("MAX_STORAGE_DAYS", "30"));
        } catch (NumberFormatException ignored) {}
        this.maxStorageDays = parsedDays;

        String apiKey = fileManager.getConfig("API_KEY", "");
        String apiUrl = fileManager.getConfig("API_URL", "https://api.ilmu.ai/v1/chat/completions");
        String model = fileManager.getConfig("MODEL", "ilmu-glm-5.3");
        this.aiHelper = new AIHelper(apiKey, apiUrl, model);

        // Load datasets from disk using plain arrays
        int[] outCount = new int[1];
        this.staffList = fileManager.loadUsers(outCount);
        this.staffCount = outCount[0];

        this.containers = fileManager.loadContainers(outCount);
        this.containerCount = outCount[0];

        this.returns = fileManager.loadReturns(outCount);
        this.returnCount = outCount[0];

        this.pickups = fileManager.loadPickups(outCount);
        this.pickupCount = outCount[0];

        this.incidents = fileManager.loadIncidents(outCount);
        this.incidentCount = outCount[0];

        ensureDefaultContainers();
    }

    private void ensureDefaultContainers() {
        if (containerCount == 0) {
            try {
                addContainer(new SharpsContainer("SC-" + branchId + "-01", 100, 0, "ACTIVE", "-"));
                addContainer(new PenBodyContainer("PC-" + branchId + "-01", 200, 0, "ACTIVE", "-", penBodyStream));
                saveContainers();
            } catch (ContainerFullException | IOException e) {
                fileManager.addWarning("Could not create the default containers: " + e.getMessage());
            }
        }
    }

    // =========================================================================
    // ARRAY GROWTH HELPERS (MANUAL COPY LOOPS - NO COLLECTIONS)
    // =========================================================================

    public void addReturn(ReturnRecord record) throws ContainerFullException {
        if (returnCount >= MAX_RETURNS) throw new ContainerFullException("returns", MAX_RETURNS);
        if (returnCount == returns.length) {
            ReturnRecord[] newArr = new ReturnRecord[Math.min(returns.length * 2, MAX_RETURNS)];
            for (int i = 0; i < returns.length; i++) newArr[i] = returns[i];
            returns = newArr;
        }
        returns[returnCount++] = record;
    }

    public void addContainer(CollectionContainer container) throws ContainerFullException {
        if (containerCount >= MAX_CONTAINERS) throw new ContainerFullException("containers", MAX_CONTAINERS);
        if (containerCount == containers.length) {
            CollectionContainer[] newArr = new CollectionContainer[Math.min(containers.length * 2, MAX_CONTAINERS)];
            for (int i = 0; i < containers.length; i++) newArr[i] = containers[i];
            containers = newArr;
        }
        containers[containerCount++] = container;
    }

    public void addPickup(PickupRecord record) throws ContainerFullException {
        if (pickupCount >= MAX_PICKUPS) throw new ContainerFullException("pickups", MAX_PICKUPS);
        if (pickupCount == pickups.length) {
            PickupRecord[] newArr = new PickupRecord[Math.min(pickups.length * 2, MAX_PICKUPS)];
            for (int i = 0; i < pickups.length; i++) newArr[i] = pickups[i];
            pickups = newArr;
        }
        pickups[pickupCount++] = record;
    }

    public void addIncident(IncidentRecord record) throws ContainerFullException {
        if (incidentCount >= MAX_INCIDENTS) throw new ContainerFullException("incidents", MAX_INCIDENTS);
        if (incidentCount == incidents.length) {
            IncidentRecord[] newArr = new IncidentRecord[Math.min(incidents.length * 2, MAX_INCIDENTS)];
            for (int i = 0; i < incidents.length; i++) newArr[i] = incidents[i];
            incidents = newArr;
        }
        incidents[incidentCount++] = record;
    }

    // =========================================================================
    // AUTHENTICATION
    // =========================================================================

    public Staff authenticate(String staffId, String pin) {
        if (staffId == null || pin == null) return null;
        for (int i = 0; i < staffCount; i++) {
            Staff s = staffList[i];
            if (s != null && s.getStaffId().equalsIgnoreCase(staffId.trim()) && s.verifyPin(pin.trim())) {
                return s;
            }
        }
        return null;
    }

    // =========================================================================
    // ID GENERATORS
    // =========================================================================

    /** The number at the end of an id such as "B101-RET-0007" when it starts with prefix, else 0. */
    private static int suffixOf(String id, String prefix) {
        if (id == null || !id.startsWith(prefix)) return 0;
        try { return Integer.parseInt(id.substring(prefix.length())); } catch (NumberFormatException e) { return 0; }
    }

    // Next id = highest number in use + 1, so a deleted or reloaded record never lets an id be reused.
    public String generateSlipId() {
        String prefix = branchId + "-RET-";
        int max = 0;
        for (int i = 0; i < returnCount; i++) max = Math.max(max, suffixOf(returns[i].getSlipId(), prefix));
        return String.format("%s%04d", prefix, max + 1);
    }

    public String generateManifestId() {
        String prefix = branchId + "-MAN-";
        int max = 0;
        for (int i = 0; i < pickupCount; i++) max = Math.max(max, suffixOf(pickups[i].getManifestId(), prefix));
        return String.format("%s%04d", prefix, max + 1);
    }

    public String generateIncidentId() {
        String prefix = branchId + "-INC-";
        int max = 0;
        for (int i = 0; i < incidentCount; i++) max = Math.max(max, suffixOf(incidents[i].getIncidentId(), prefix));
        return String.format("%s%04d", prefix, max + 1);
    }

    private int nextContainerNumber(String prefix) {
        int max = 0;
        for (int i = 0; i < containerCount; i++) max = Math.max(max, suffixOf(containers[i].getContainerId(), prefix));
        return max + 1;
    }

    // =========================================================================
    // CONTAINER ROUTING & RETRIEVAL
    // =========================================================================

    public CollectionContainer findContainer(String id) {
        if (id == null) return null;
        for (int i = 0; i < containerCount; i++) {
            if (containers[i] != null && containers[i].getContainerId().equalsIgnoreCase(id.trim())) {
                return containers[i];
            }
        }
        return null;
    }

    public SharpsContainer getActiveSharpsContainer(int unitsNeeded) throws ContainerFullException {
        // First look for active container with capacity
        for (int i = 0; i < containerCount; i++) {
            CollectionContainer c = containers[i];
            if (c instanceof SharpsContainer && "ACTIVE".equalsIgnoreCase(c.getStatus())) {
                if (c.canAccept(unitsNeeded)) {
                    return (SharpsContainer) c;
                }
            }
        }
        // If an active one exists but is full, throw ContainerFullException
        for (int i = 0; i < containerCount; i++) {
            CollectionContainer c = containers[i];
            if (c instanceof SharpsContainer && "ACTIVE".equalsIgnoreCase(c.getStatus())) {
                throw new ContainerFullException(c.getContainerId(), c.getCapacity(), c.getCurrentCount());
            }
        }
        return null;
    }

    public PenBodyContainer getActivePenBodyContainer(int unitsNeeded) throws ContainerFullException {
        for (int i = 0; i < containerCount; i++) {
            CollectionContainer c = containers[i];
            if (c instanceof PenBodyContainer && "ACTIVE".equalsIgnoreCase(c.getStatus())) {
                if (c.canAccept(unitsNeeded)) {
                    return (PenBodyContainer) c;
                }
            }
        }
        for (int i = 0; i < containerCount; i++) {
            CollectionContainer c = containers[i];
            if (c instanceof PenBodyContainer && "ACTIVE".equalsIgnoreCase(c.getStatus())) {
                throw new ContainerFullException(c.getContainerId(), c.getCapacity(), c.getCurrentCount());
            }
        }
        return null;
    }

    public SharpsContainer createNewSharpsContainer(int capacity) throws ContainerFullException, IOException {
        String prefix = "SC-" + branchId + "-";
        SharpsContainer sc = new SharpsContainer(String.format("%s%02d", prefix, nextContainerNumber(prefix)), capacity, 0, "ACTIVE", "-");
        addAndSave(sc);
        return sc;
    }

    public PenBodyContainer createNewPenBodyContainer(int capacity) throws ContainerFullException, IOException {
        String prefix = "PC-" + branchId + "-";
        PenBodyContainer pbc = new PenBodyContainer(String.format("%s%02d", prefix, nextContainerNumber(prefix)), capacity, 0, "ACTIVE", "-", penBodyStream);
        addAndSave(pbc);
        return pbc;
    }

    /** Adds and saves; if the save fails the container is taken out again. */
    private void addAndSave(CollectionContainer c) throws ContainerFullException, IOException {
        addContainer(c);
        try {
            saveContainers();
        } catch (IOException e) {
            containers[--containerCount] = null;
            throw e;
        }
    }

    // =========================================================================
    // BUSINESS TRANSACTION: RETURN INTAKE
    // =========================================================================

    public ReturnRecord processReturnIntake(String slipId, String date, Staff staff,
                                           String reason, String condition, String expiry,
                                           int penCount, int needleCount, boolean needleAttached,
                                           String incidentNote, boolean counselled, boolean aiUsed,
                                           SharpsContainer targetSharps, PenBodyContainer targetPenBody)
            throws ContainerFullException, SafetyGateException, IOException {

        // Remember the state so a refusal or a failed save leaves memory exactly as it was.
        int[] counts = new int[containerCount];
        for (int i = 0; i < containerCount; i++) counts[i] = containers[i].getCurrentCount();
        int oldReturns = returnCount, oldIncidents = incidentCount;
        int sharpsBefore = targetSharps != null ? targetSharps.currentCount : 0;
        int penBefore = targetPenBody != null ? targetPenBody.currentCount : 0;
        try {
            return intake(slipId, date, staff, reason, condition, expiry, penCount, needleCount, needleAttached,
                    incidentNote, counselled, aiUsed, targetSharps, targetPenBody);
        } catch (ContainerFullException | SafetyGateException | IOException | RuntimeException e) {
            for (int i = 0; i < counts.length; i++) containers[i].currentCount = counts[i];
            if (targetSharps != null) targetSharps.currentCount = sharpsBefore;
            if (targetPenBody != null) targetPenBody.currentCount = penBefore;
            while (returnCount > oldReturns) returns[--returnCount] = null;
            while (incidentCount > oldIncidents) incidents[--incidentCount] = null;
            throw e;
        }
    }

    private ReturnRecord intake(String slipId, String date, Staff staff,
                                String reason, String condition, String expiry,
                                int penCount, int needleCount, boolean needleAttached,
                                String incidentNote, boolean counselled, boolean aiUsed,
                                SharpsContainer targetSharps, PenBodyContainer targetPenBody)
            throws ContainerFullException, SafetyGateException, IOException {

        String sharpsId = "N/A";
        String penBodyId = "N/A";
        String action;

        if (needleAttached) {
            // NEVER REFUSE POLICY: Route entire assembly to rigid SharpsContainer
            if (targetSharps == null) {
                targetSharps = getActiveSharpsContainer(penCount);
            }
            if (targetSharps == null) {
                throw new SafetyGateException("No active Sharps container available for biohazard needle-attached return.");
            }
            targetSharps.addItem(penCount);
            sharpsId = targetSharps.getContainerId();
            action = "BIOHAZARD_WHOLE_PEN_SHARPS";

            // Record clinical incident with masked NRIC
            String incId = generateIncidentId();
            IncidentRecord incident = new IncidentRecord(incId, date, slipId, "NEEDLE_ATTACHED", staff.getStaffId(), incidentNote);
            addIncident(incident);

        } else {
            // Normal detached return
            if (needleCount > 0) {
                if (targetSharps == null) {
                    targetSharps = getActiveSharpsContainer(needleCount);
                }
                if (targetSharps == null) {
                    throw new SafetyGateException("No active Sharps container available for detached needles.");
                }
                targetSharps.addItem(needleCount);
                sharpsId = targetSharps.getContainerId();
            }

            if (penCount > 0) {
                if (targetPenBody == null) {
                    targetPenBody = getActivePenBodyContainer(penCount);
                }
                if (targetPenBody == null) {
                    throw new SafetyGateException("No active Pen-Body container available for pen casings.");
                }
                targetPenBody.addItem(penCount);
                penBodyId = targetPenBody.getContainerId();
            }
            action = "RECYCLED_POLYMER_STREAM";
        }

        String wastageCategory = ReturnRecord.computeWastageCategory(condition, expiry);
        ReturnRecord record = new ReturnRecord(slipId, date, staff.getStaffId(), reason, condition, expiry,
                wastageCategory, needleCount, penCount, needleAttached, sharpsId, penBodyId, counselled, action, aiUsed);

        addReturn(record);
        saveAll();
        return record;
    }

    // =========================================================================
    // BUSINESS TRANSACTION: PICKUP & CONSIGNMENT MANIFEST
    // =========================================================================

    public ManifestReport dispatchContainerPickup(String containerId, String contractor, Staff staff, String date)
            throws IOException {
        CollectionContainer container = findContainer(containerId);
        if (container == null) {
            throw new IllegalArgumentException("Container " + containerId + " not found.");
        }
        if (!"SEALED".equalsIgnoreCase(container.getStatus()) && !"ACTIVE".equalsIgnoreCase(container.getStatus())) {
            throw new IllegalStateException("Container " + containerId + " is already collected.");
        }

        String manifestId = generateManifestId();
        String oldStatus = container.getStatus();
        container.markCollected();
        try {
            PickupRecord pickup = new PickupRecord(manifestId, container.getContainerId(), container.getType(),
                    date, contractor, staff.getStaffId(), container.getCurrentCount());
            addPickup(pickup);
            try {
                ManifestReport report = new ManifestReport("REP-" + manifestId, date, branchId,
                        manifestId, container, contractor, staff.getStaffId());
                String manifestPath = fileManager.getReportsDir() + manifestId + "_manifest.txt";
                report.saveToFile(manifestPath);
                try {
                    saveAll();
                } catch (IOException e) {
                    java.nio.file.Files.deleteIfExists(new File(manifestPath).toPath()); // no manifest for an unrecorded pickup
                    throw e;
                }
                return report;
            } catch (IOException e) {
                pickups[--pickupCount] = null;
                throw e;
            }
        } catch (ContainerFullException e) {
            container.setStatus(oldStatus);
            throw new IOException(e.getMessage(), e);
        } catch (IOException | RuntimeException e) {
            container.setStatus(oldStatus);
            throw e;
        }
    }

    // =========================================================================
    // REPORT GENERATION
    // =========================================================================

    public MonthlyReport generateMonthlyReport(String targetMonth) throws IOException {
        String repId = "REP-M-" + branchId + "-" + (targetMonth.equals("ALL") ? "ALL" : targetMonth.replace("-", ""));
        String genDate = LocalDate.now().toString();

        MonthlyReport report = new MonthlyReport(repId, genDate, branchId, returns, returnCount,
                incidents, incidentCount, pickups, pickupCount, costPerPen, targetMonth);

        String path = fileManager.getReportsDir() + repId + ".txt";
        report.saveToFile(path);
        return report;
    }

    // =========================================================================
    // SAVERS
    // =========================================================================

    public void saveContainers() throws IOException {
        fileManager.saveContainers(containers, containerCount);
    }

    /** Takes back returns added after the first n (used when a merge could not be completed). */
    public void discardReturnsAfter(int n) {
        while (returnCount > n) returns[--returnCount] = null;
    }

    /** Saves all four data files together; throws if any write fails (the files are then unchanged). */
    public void saveAll() throws IOException {
        fileManager.saveAll(containers, containerCount, returns, returnCount, incidents, incidentCount, pickups, pickupCount);
    }

    // Getters for UI layer
    public FileManager getFileManager() { return fileManager; }
    public AIHelper getAiHelper() { return aiHelper; }
    public String getBranchId() { return branchId; }
    public double getCostPerPen() { return costPerPen; }
    public String getPenBodyStream() { return penBodyStream; }
    public int getMaxStorageDays() { return maxStorageDays; }
    public Staff[] getStaffList() { return staffList; }
    public int getStaffCount() { return staffCount; }
    public CollectionContainer[] getContainers() { return containers; }
    public int getContainerCount() { return containerCount; }
    public ReturnRecord[] getReturns() { return returns; }
    public int getReturnCount() { return returnCount; }
    public PickupRecord[] getPickups() { return pickups; }
    public int getPickupCount() { return pickupCount; }
    public IncidentRecord[] getIncidents() { return incidents; }
    public int getIncidentCount() { return incidentCount; }
}
