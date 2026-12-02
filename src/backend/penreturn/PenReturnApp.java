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
    public static final int MAX_RETURNS = 2000;
    public static final int MAX_PICKUPS = 500;
    public static final int MAX_INCIDENTS = 1000;
    public static final int MAX_CONTAINERS = 200;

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
    private final int sharpsCapacity;
    private final int penBodyCapacity;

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

        this.sharpsCapacity = configuredCapacity("SHARPS_CAPACITY", 150);
        this.penBodyCapacity = configuredCapacity("PENBODY_CAPACITY", 100);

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

        ensureActiveContainers();
    }

    /** Spec 5.4: a number of at least 100, else a warning and the default. */
    private int configuredCapacity(String key, int def) {
        String v = fileManager.getConfig(key, String.valueOf(def));
        try {
            int n = Integer.parseInt(v.trim());
            if (n >= 100) return n;
        } catch (NumberFormatException ignored) { }
        fileManager.addWarning(key + " must be a number of at least 100 (got \"" + v + "\"); using " + def + ".");
        return def;
    }

    /** Makes sure each type has one ACTIVE bin (also when the others are SEALED or COLLECTED). */
    private void ensureActiveContainers() {
        boolean changed = false;
        for (int t = 0; t < 2; t++) {
            boolean sharps = t == 0;
            if (activeCount(sharps) > 1) fileManager.addWarning("containers.txt has more than one ACTIVE " + (sharps ? "sharps" : "pen-body") + " container; the first one is used.");
            if (activeOf(sharps) != null) continue;
            try {
                addContainer(newBin(sharps, nextId(sharps), capacityFor(sharps)));
                changed = true;
            } catch (ContainerFullException e) {
                fileManager.addWarning("Could not create the " + (sharps ? "sharps" : "pen-body") + " container: " + e.getMessage());
            }
        }
        if (changed) {
            try { saveContainers(); } catch (IOException e) { fileManager.addWarning("Could not save the new containers: " + e.getMessage()); }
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

    // ---- one ACTIVE bin per type, chosen by the system (spec 5.4) ----

    private String prefixOf(boolean sharps) { return (sharps ? "SC-" : "PC-") + branchId + "-"; }

    private String nextId(boolean sharps) {
        return String.format("%s%02d", prefixOf(sharps), nextContainerNumber(prefixOf(sharps)));
    }

    private CollectionContainer newBin(boolean sharps, String id, int capacity) {
        return sharps ? new SharpsContainer(id, capacity, 0, "ACTIVE", "-")
                      : new PenBodyContainer(id, capacity, 0, "ACTIVE", "-", penBodyStream);
    }

    private int activeCount(boolean sharps) {
        int n = 0;
        for (int i = 0; i < containerCount; i++)
            if (containers[i] != null && (containers[i] instanceof SharpsContainer) == sharps && "ACTIVE".equalsIgnoreCase(containers[i].getStatus())) n++;
        return n;
    }

    /** The ACTIVE bin of that type (the first, if an old file has several), or null. */
    private CollectionContainer activeOf(boolean sharps) {
        for (int i = 0; i < containerCount; i++) {
            CollectionContainer c = containers[i];
            if (c != null && (c instanceof SharpsContainer) == sharps && "ACTIVE".equalsIgnoreCase(c.getStatus())) return c;
        }
        return null;
    }

    /** Capacity for a new bin: copied from the latest bin of that type, else from the config. */
    private int capacityFor(boolean sharps) {
        int best = -1, cap = 0;
        for (int i = 0; i < containerCount; i++) {
            if ((containers[i] instanceof SharpsContainer) != sharps || containers[i].getCapacity() <= 0) continue;
            int num = suffixOf(containers[i].getContainerId(), prefixOf(sharps));
            if (num >= best) { best = num; cap = containers[i].getCapacity(); }
        }
        if (best >= 0) return cap;
        return sharps ? sharpsCapacity : penBodyCapacity;
    }

    /** State of the container list, to put back when a save or an add fails. */
    private static class Snap {
        int n; int[] count; String[] status, sealed;
    }

    private Snap snapshot() {
        Snap s = new Snap();
        s.n = containerCount;
        s.count = new int[s.n]; s.status = new String[s.n]; s.sealed = new String[s.n];
        for (int i = 0; i < s.n; i++) {
            s.count[i] = containers[i].currentCount; s.status[i] = containers[i].status; s.sealed[i] = containers[i].sealedDate;
        }
        return s;
    }

    private void restore(Snap s) {
        while (containerCount > s.n) containers[--containerCount] = null;
        for (int i = 0; i < s.n; i++) {
            containers[i].currentCount = s.count[i]; containers[i].status = s.status[i]; containers[i].sealedDate = s.sealed[i];
        }
    }

    /**
     * Decides, without changing anything, which bin each record goes to. A record is never split;
     * records of one visit may land in different bins. When a record does not fit in the ACTIVE bin
     * the plan seals it (with date) and opens a replacement of the same type and capacity.
     * Only a record bigger than a whole empty bin throws ContainerFullException.
     * New bin ids are the ones the bins will really get.
     */
    public VisitPlan planVisit(BuiltRecord[] records, String date) throws ContainerFullException {
        int n = records.length;
        String[] sIds = new String[n], pIds = new String[n];
        VisitPlan.Replacement[] reps = new VisitPlan.Replacement[2 * n];
        int repCount = 0;
        for (int t = 0; t < 2; t++) {
            boolean sharps = t == 0;
            CollectionContainer act = activeOf(sharps);
            String curId = act != null ? act.getContainerId() : null;
            int cap = act != null && act.getCapacity() > 0 ? act.getCapacity() : capacityFor(sharps);
            int room = act != null && act.getCapacity() > 0 ? Math.max(0, cap - act.getCurrentCount()) : 0; // a bin with capacity 0 holds nothing
            int next = nextContainerNumber(prefixOf(sharps));
            for (int i = 0; i < n; i++) {
                int items = sharps ? records[i].sharpsItems() : records[i].penBodyItems();
                if (items <= 0) continue;
                if (items > cap) throw new ContainerFullException(curId != null ? curId : prefixOf(sharps) + "new", cap, 0);
                if (curId == null || items > room) {
                    String newId = String.format("%s%02d", prefixOf(sharps), next++);
                    reps[repCount++] = new VisitPlan.Replacement(sharps, curId, newId, cap);
                    curId = newId;
                    room = cap;
                }
                (sharps ? sIds : pIds)[i] = curId;
                room -= items;
            }
        }
        if (containerCount + repCount > MAX_CONTAINERS) throw new ContainerFullException("containers", MAX_CONTAINERS);
        VisitPlan.Replacement[] used = new VisitPlan.Replacement[repCount];
        for (int i = 0; i < repCount; i++) used[i] = reps[i];
        return new VisitPlan(date, records, sIds, pIds, used);
    }

    /** True if id is an ACTIVE bin now or a bin the plan itself opens. */
    private boolean isCurrent(VisitPlan plan, String id) {
        CollectionContainer c = findContainer(id);
        if (c != null) return "ACTIVE".equalsIgnoreCase(c.getStatus());
        for (int i = 0; i < plan.replacements.length; i++) if (plan.replacements[i].newId.equals(id)) return true;
        return false;
    }

    /**
     * Carries out a plan in memory only: seals and replaces the bins, then adds each record's items.
     * No save. If it fails, memory is put back exactly as it was.
     */
    public void applyPlan(VisitPlan plan) throws ContainerFullException {
        // the plan must still match memory (nothing is changed before this passes)
        for (int i = 0; i < plan.replacements.length; i++) {
            VisitPlan.Replacement r = plan.replacements[i];
            if (findContainer(r.newId) != null) throw new IllegalStateException("The plan is out of date: " + r.newId + " already exists.");
            if (r.oldId != null && !isCurrent(plan, r.oldId)) throw new IllegalStateException("The plan is out of date: " + r.oldId + " is not ACTIVE.");
        }
        for (int i = 0; i < plan.records.length; i++) {
            if (plan.sharpsIds[i] != null && !isCurrent(plan, plan.sharpsIds[i])) throw new IllegalStateException("The plan is out of date: " + plan.sharpsIds[i] + " is not ACTIVE.");
            if (plan.penBodyIds[i] != null && !isCurrent(plan, plan.penBodyIds[i])) throw new IllegalStateException("The plan is out of date: " + plan.penBodyIds[i] + " is not ACTIVE.");
        }
        Snap snap = snapshot();
        try {
            // open the new bins, deposit while the old ones are still ACTIVE, then seal the old ones
            for (int i = 0; i < plan.replacements.length; i++) {
                VisitPlan.Replacement r = plan.replacements[i];
                addContainer(newBin(r.sharps, r.newId, r.capacity));
            }
            for (int i = 0; i < plan.records.length; i++) {
                if (plan.sharpsIds[i] != null) findContainer(plan.sharpsIds[i]).addItem(plan.records[i].sharpsItems());
                if (plan.penBodyIds[i] != null) findContainer(plan.penBodyIds[i]).addItem(plan.records[i].penBodyItems());
            }
            for (int i = 0; i < plan.replacements.length; i++) {
                if (plan.replacements[i].oldId != null) findContainer(plan.replacements[i].oldId).seal(plan.date);
            }
        } catch (ContainerFullException | RuntimeException e) {
            restore(snap);
            throw e;
        }
    }

    /**
     * Manual seal (ACTIVE to SEALED) of a non-empty bin with the given date, then opens the
     * replacement ACTIVE bin of the same type and capacity. Saves; if it cannot save, memory is
     * put back. Returns the new ACTIVE bin.
     */
    public CollectionContainer sealContainer(String id, String date) throws ValidationException, ContainerFullException, IOException {
        CollectionContainer c = findContainer(id);
        if (c == null) throw new ValidationException("Container " + id + " not found.");
        if (!"ACTIVE".equalsIgnoreCase(c.getStatus())) throw new ValidationException("Container " + id + " is already " + c.getStatus() + ".");
        if (c.getCurrentCount() == 0) throw new ValidationException("Container " + id + " is empty, so there is nothing to seal.");
        Snap snap = snapshot();
        try {
            boolean sharps = c instanceof SharpsContainer;
            c.seal(date);
            CollectionContainer fresh = activeOf(sharps);
            if (fresh == null) {
                fresh = newBin(sharps, nextId(sharps), c.getCapacity());
                addContainer(fresh);
            }
            saveContainers();
            return fresh;
        } catch (ContainerFullException | IOException | RuntimeException e) {
            restore(snap);
            throw e;
        }
    }

    /** Text for the dashboard when an ACTIVE bin is 80% full or more (spec P1: 80-99 nearly full, 100 full); "" if none. */
    public String fillWarning() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < containerCount; i++) {
            CollectionContainer c = containers[i];
            if (c == null || !"ACTIVE".equalsIgnoreCase(c.getStatus())) continue;
            double pct = c.getFillPercentage();
            if (pct < 80) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(c instanceof SharpsContainer ? "Sharps bin " : "Pen-body bin ").append(c.getContainerId())
              .append(pct >= 100 ? " is full (" : " is nearly full (").append(c.getCurrentCount()).append('/').append(c.getCapacity()).append(").");
        }
        return sb.toString();
    }

    // =========================================================================
    // BUSINESS TRANSACTION: COMPLETE / CANCEL A VISIT (spec P2-P6)
    // =========================================================================

    /** Asked once, with the whole plan, when bins must be sealed and replaced (spec 5.4). True = go ahead. */
    public interface ReplacementConfirmer {
        boolean confirm(VisitPlan plan);
    }

    /** The records and bins a visit would use, with nothing changed (for the pharmacist's bin cards). */
    public VisitPlan previewVisit(PendingReturn visit, LocalDate date) throws ValidationException, ContainerFullException {
        return planVisit(ReturnRecord.buildRecords(visit, date), date.toString());
    }

    // Visits whose records are saved but whose pending.txt line could not be removed (double failure):
    // refused here so they cannot be recorded twice; the pharmacist must cancel them.
    private String[] recordedVisits = new String[8];
    private int recordedCount = 0;

    private boolean isRecorded(String day, String visitNo) {
        for (int i = 0; i < recordedCount; i++) if ((day + "/" + visitNo).equalsIgnoreCase(recordedVisits[i])) return true;
        return false;
    }

    private void markRecorded(String day, String visitNo) {
        if (recordedCount == recordedVisits.length) recordedVisits = java.util.Arrays.copyOf(recordedVisits, recordedCount * 2);
        recordedVisits[recordedCount++] = day + "/" + visitNo;
    }

    private void unmarkRecorded(String day, String visitNo) {
        for (int i = 0; i < recordedCount; i++) {
            if ((day + "/" + visitNo).equalsIgnoreCase(recordedVisits[i])) {
                for (int j = i; j < recordedCount - 1; j++) recordedVisits[j] = recordedVisits[j + 1];
                recordedVisits[--recordedCount] = null;
                return;
            }
        }
    }

    /** Applies the plan and adds the records and incidents in memory (no save). */
    private void addVisitRecords(VisitPlan plan, BuiltRecord[] recs, String day, String staffId, boolean counselled,
                                 boolean aiUsed, String note) throws ContainerFullException {
        applyPlan(plan);
        for (int i = 0; i < recs.length; i++) {
            String slip = generateSlipId();
            addReturn(recs[i].toReturnRecord(slip, day, staffId, plan.sharpsIds[i], plan.penBodyIds[i], counselled, aiUsed));
            if (recs[i].incidentType != null) {
                addIncident(new IncidentRecord(generateIncidentId(), day, slip, recs[i].incidentType, staffId, note));
            }
        }
    }

    private void undoVisit(Snap snap, int returns0, int incidents0) {
        restore(snap);
        while (returnCount > returns0) returns[--returnCount] = null;
        while (incidentCount > incidents0) incidents[--incidentCount] = null;
    }

    /**
     * Completes a pending visit, or a walk-in the pharmacist built (visit number empty). The visit object is
     * what the pharmacist corrected; it is not changed except that empty pens get expiry NONE.
     * Order: build records (ValidationException) -> note check -> safety ticks and side-effects notice
     * (SafetyGateException) -> plan bins -> confirm every replacement (declined: ValidationException
     * "replacement_declined", nothing saved) -> apply in memory -> add records and incidents -> save the
     * four data files together -> remove the visit from pending.txt (tried twice).
     * Any failure before the data files are written puts all memory back. If the removal then fails, the
     * data files are written back from the restored memory (nothing recorded, visit still pending). If that
     * write-back also fails, the records ARE on disk, so memory is made to match the disk (records kept), the
     * visit is marked as recorded (completing it again is refused) and the IOException says to cancel it.
     * Array limits throw ValidationException "full". incidentNote (line breaks become spaces, max 140, no
     * 9+ digit run) goes on each NEEDLE_ATTACHED incident; it is checked always but stored only there.
     * confirm may be null: a visit that needs a replacement is then declined.
     */
    public VisitResult completeVisit(PendingReturn visit, Staff staff, LocalDate date, SafetyChecks checks,
                                     boolean noticeAcknowledged, boolean counselled, boolean aiUsed,
                                     String incidentNote, ReplacementConfirmer confirm)
            throws ValidationException, SafetyGateException, ContainerFullException, IOException {
        String day = date.toString();
        String visitNo = visit.getVisitNo();
        boolean walkIn = visitNo == null || visitNo.isEmpty();
        if (!walkIn && isRecorded(day, visitNo)) {
            throw new ValidationException("Visit " + visitNo + " was already recorded but could not be removed from the pending list. Cancel it; do not complete it again.");
        }
        if (!walkIn && fileManager.findPending(visitNo, day) == null) throw new ValidationException("No pending visit found.");

        BuiltRecord[] recs = ReturnRecord.buildRecords(visit, date);
        String note = incidentNote == null ? "" : incidentNote.replace('\r', ' ').replace('\n', ' ').replace('|', '/').trim();
        ClinicalValidator.requireNoLongNumber(note);
        if (note.length() > 140) throw new ValidationException("Keep the incident note to 140 characters.");

        String missing = (checks == null ? new SafetyChecks() : checks).firstMissing(SafetyChecks.required(recs));
        if (missing != null) throw new SafetyGateException(missing);
        for (int i = 0; i < visit.getGroupCount(); i++) {
            if ("SIDE_EFFECTS".equals(visit.getGroup(i).reason) && !noticeAcknowledged) {
                throw new SafetyGateException("Acknowledge the side-effects notice: refer the patient to the prescriber.");
            }
        }

        VisitPlan plan;
        try {
            plan = planVisit(recs, day);
        } catch (ContainerFullException e) {
            if ("containers".equals(e.getContainerId())) throw new ValidationException("full", e.getMessage());
            throw e;
        }
        int attached = 0;
        for (int i = 0; i < recs.length; i++) if (recs[i].incidentType != null) attached++;
        if (returnCount + recs.length > MAX_RETURNS) throw new ValidationException("full", "The returns list is full (maximum " + MAX_RETURNS + ").");
        if (incidentCount + attached > MAX_INCIDENTS) throw new ValidationException("full", "The incidents list is full (maximum " + MAX_INCIDENTS + ").");
        if (plan.needsReplacement() && (confirm == null || !confirm.confirm(plan))) {
            throw new ValidationException("replacement_declined", "Replacement not confirmed. Nothing was saved; the visit stays pending.");
        }

        Snap snap = snapshot();
        int returns0 = returnCount, incidents0 = incidentCount;
        try {
            addVisitRecords(plan, recs, day, staff.getStaffId(), counselled, aiUsed, note);
            saveAll();
        } catch (ContainerFullException | IOException | RuntimeException e) {
            undoVisit(snap, returns0, incidents0);
            throw e;
        }

        if (!walkIn && !fileManager.removePending(visitNo, day) && !fileManager.removePending(visitNo, day)) {
            undoVisit(snap, returns0, incidents0);
            try {
                saveAll();
            } catch (IOException again) {
                // the records are on disk: make memory match, and refuse a second completion
                try { addVisitRecords(plan, recs, day, staff.getStaffId(), counselled, aiUsed, note); }
                catch (ContainerFullException | RuntimeException cannot) { throw new IllegalStateException("Memory no longer matches the saved files; restart the program.", cannot); }
                markRecorded(day, visitNo);
                throw new IOException("The records ARE saved, but visit " + visitNo + " is still in the pending list. Cancel visit " + visitNo
                        + " (do not complete it again). " + again.getMessage(), again);
            }
            throw new IOException("Could not remove visit " + visitNo + " from the pending list. Nothing was recorded.");
        }

        ReturnRecord[] outR = new ReturnRecord[recs.length];
        for (int i = 0; i < recs.length; i++) outR[i] = returns[returns0 + i];
        IncidentRecord[] outI = new IncidentRecord[incidentCount - incidents0];
        for (int i = 0; i < outI.length; i++) outI[i] = incidents[incidents0 + i];
        if (walkIn) {
            try { visitNo = fileManager.nextVisitNumber(day); }
            catch (ValidationException e) { visitNo = null; fileManager.addWarning("The walk-in was saved but could not be given a visit number."); }
        }
        return new VisitResult(visitNo, outR, outI, plan);
    }

    /** Cancels a pending visit: deletes it from pending.txt; nothing else changes (spec P6). */
    public void cancelVisit(String visitNo, LocalDate date) throws ValidationException {
        String day = date.toString();
        if (visitNo == null || fileManager.findPending(visitNo, day) == null) throw new ValidationException("No pending visit found.");
        if (!fileManager.removePending(visitNo, day)) throw new ValidationException("server", "Could not cancel the visit. Nothing was changed.");
        unmarkRecorded(day, visitNo);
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
