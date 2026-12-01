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
        this.fileManager = new FileManager();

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
            addContainer(new SharpsContainer("SC-" + branchId + "-01", 100, 0, "ACTIVE", "-"));
            addContainer(new PenBodyContainer("PC-" + branchId + "-01", 200, 0, "ACTIVE", "-", penBodyStream));
            saveContainers();
        }
    }

    // =========================================================================
    // ARRAY GROWTH HELPERS (MANUAL COPY LOOPS - NO COLLECTIONS)
    // =========================================================================

    public void addReturn(ReturnRecord record) {
        if (returnCount == returns.length) {
            ReturnRecord[] newArr = new ReturnRecord[returns.length * 2];
            for (int i = 0; i < returns.length; i++) newArr[i] = returns[i];
            returns = newArr;
        }
        returns[returnCount++] = record;
    }

    public void addContainer(CollectionContainer container) {
        if (containerCount == containers.length) {
            CollectionContainer[] newArr = new CollectionContainer[containers.length * 2];
            for (int i = 0; i < containers.length; i++) newArr[i] = containers[i];
            containers = newArr;
        }
        containers[containerCount++] = container;
    }

    public void addPickup(PickupRecord record) {
        if (pickupCount == pickups.length) {
            PickupRecord[] newArr = new PickupRecord[pickups.length * 2];
            for (int i = 0; i < pickups.length; i++) newArr[i] = pickups[i];
            pickups = newArr;
        }
        pickups[pickupCount++] = record;
    }

    public void addIncident(IncidentRecord record) {
        if (incidentCount == incidents.length) {
            IncidentRecord[] newArr = new IncidentRecord[incidents.length * 2];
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

    public String generateSlipId() {
        return String.format("%s-RET-%04d", branchId, returnCount + 1);
    }

    public String generateManifestId() {
        return String.format("%s-MAN-%04d", branchId, pickupCount + 1);
    }

    public String generateIncidentId() {
        return String.format("%s-INC-%04d", branchId, incidentCount + 1);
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

    public SharpsContainer createNewSharpsContainer(int capacity) {
        int index = 1;
        for (int i = 0; i < containerCount; i++) {
            if (containers[i] instanceof SharpsContainer) index++;
        }
        String id = String.format("SC-%s-%02d", branchId, index);
        SharpsContainer sc = new SharpsContainer(id, capacity, 0, "ACTIVE", "-");
        addContainer(sc);
        saveContainers();
        return sc;
    }

    public PenBodyContainer createNewPenBodyContainer(int capacity) {
        int index = 1;
        for (int i = 0; i < containerCount; i++) {
            if (containers[i] instanceof PenBodyContainer) index++;
        }
        String id = String.format("PC-%s-%02d", branchId, index);
        PenBodyContainer pbc = new PenBodyContainer(id, capacity, 0, "ACTIVE", "-", penBodyStream);
        addContainer(pbc);
        saveContainers();
        return pbc;
    }

    // =========================================================================
    // BUSINESS TRANSACTION: RETURN INTAKE
    // =========================================================================

    public ReturnRecord processReturnIntake(String slipId, String date, Staff staff,
                                           String reason, String condition, String expiry,
                                           int penCount, int needleCount, boolean needleAttached,
                                           String incidentNote, boolean counselled, boolean aiUsed,
                                           SharpsContainer targetSharps, PenBodyContainer targetPenBody)
            throws ContainerFullException, SafetyGateException {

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
        container.markCollected();

        PickupRecord pickup = new PickupRecord(manifestId, container.getContainerId(), container.getType(),
                date, contractor, staff.getStaffId(), container.getCurrentCount());
        addPickup(pickup);
        saveContainers();
        fileManager.savePickups(pickups, pickupCount);

        ManifestReport report = new ManifestReport("REP-" + manifestId, date, branchId,
                manifestId, container, contractor, staff.getStaffId());

        String path = fileManager.getReportsDir() + manifestId + "_manifest.txt";
        report.saveToFile(path);
        return report;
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

    public void saveContainers() {
        fileManager.saveContainers(containers, containerCount);
    }

    public void saveAll() {
        fileManager.saveContainers(containers, containerCount);
        fileManager.saveReturns(returns, returnCount);
        fileManager.saveIncidents(incidents, incidentCount);
        fileManager.savePickups(pickups, pickupCount);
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
