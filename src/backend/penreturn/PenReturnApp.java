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
 *
 * One instance is shared by the Swing window and the HTTP server threads: its methods are synchronized on
 * the instance (the AI calls are not, so a slow reply never blocks the others). Never hold that lock across
 * a dialog: while the web server runs, a ReplacementConfirmer must answer from what it already knows.
 */
public class PenReturnApp {
    // Fixed maximum for each plain-array store; adding past it throws ContainerFullException.
    public static final int MAX_RETURNS = 2000;
    public static final int MAX_PICKUPS = 500;
    public static final int MAX_INCIDENTS = 1000;
    public static final int MAX_CONTAINERS = 200;
    static final double DEFAULT_COST_PER_PEN = 18.50;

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
    private final boolean costIsDefault;
    private final String penBodyStream;
    private final int sharpsCapacity;
    private final int penBodyCapacity;
    private final boolean demoData; // DEMO_DATA=true: staff pages label every figure as made up
    private final boolean patientMotion; // PATIENT_MOTION=off: the patient screen keeps Kenya and the words still

    public PenReturnApp() {
        this(new FileManager());
    }

    /** For tests: uses the given file manager (and so its data folder). */
    PenReturnApp(FileManager fileManager) {
        this.fileManager = fileManager;

        this.branchId = fileManager.getConfig("BRANCH_ID", "B101");
        double parsedCost = Double.NaN;
        try {
            parsedCost = Double.parseDouble(fileManager.getConfig("COST_PER_PEN", "").trim());
        } catch (NumberFormatException ignored) {}
        this.costIsDefault = !(parsedCost > 0 && parsedCost <= 100000);
        this.costPerPen = costIsDefault ? DEFAULT_COST_PER_PEN : parsedCost;
        if (costIsDefault) fileManager.addWarning("COST_PER_PEN is missing or invalid; using the default " + MonthlyReport.Totals.rm(DEFAULT_COST_PER_PEN) + ".");

        this.penBodyStream = fileManager.getConfig("PENBODY_STREAM", "PHARMACEUTICAL_PLASTIC_RECYCLING");
        this.sharpsCapacity = configuredCapacity("SHARPS_CAPACITY", 150);
        this.penBodyCapacity = configuredCapacity("PENBODY_CAPACITY", 100);
        this.demoData = "true".equalsIgnoreCase(fileManager.getConfig("DEMO_DATA", "false").trim());
        this.patientMotion = !"off".equalsIgnoreCase(fileManager.getConfig("PATIENT_MOTION", "on").trim());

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

    public synchronized void addReturn(ReturnRecord record) throws ContainerFullException {
        if (returnCount >= MAX_RETURNS) throw new ContainerFullException("returns", MAX_RETURNS);
        if (returnCount == returns.length) {
            ReturnRecord[] newArr = new ReturnRecord[Math.min(returns.length * 2, MAX_RETURNS)];
            for (int i = 0; i < returns.length; i++) newArr[i] = returns[i];
            returns = newArr;
        }
        returns[returnCount++] = record;
    }

    public synchronized void addContainer(CollectionContainer container) throws ContainerFullException {
        if (containerCount >= MAX_CONTAINERS) throw new ContainerFullException("containers", MAX_CONTAINERS);
        if (containerCount == containers.length) {
            CollectionContainer[] newArr = new CollectionContainer[Math.min(containers.length * 2, MAX_CONTAINERS)];
            for (int i = 0; i < containers.length; i++) newArr[i] = containers[i];
            containers = newArr;
        }
        containers[containerCount++] = container;
    }

    public synchronized void addPickup(PickupRecord record) throws ContainerFullException {
        if (pickupCount >= MAX_PICKUPS) throw new ContainerFullException("pickups", MAX_PICKUPS);
        if (pickupCount == pickups.length) {
            PickupRecord[] newArr = new PickupRecord[Math.min(pickups.length * 2, MAX_PICKUPS)];
            for (int i = 0; i < pickups.length; i++) newArr[i] = pickups[i];
            pickups = newArr;
        }
        pickups[pickupCount++] = record;
    }

    public synchronized void addIncident(IncidentRecord record) throws ContainerFullException {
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

    // Login lock (spec 4.3): 3 wrong attempts on one account lock it for 60 s. Counts are kept only for
    // real accounts, in arrays parallel to staffList (so there is nothing to evict); unknown IDs are not
    // tracked and fail with the same message.
    static final int LOGIN_TRIES = 3;
    static final long LOCK_MILLIS = 60_000L;
    /** Clock in milliseconds; tests replace it so they need not sleep. */
    java.util.function.LongSupplier clock = System::currentTimeMillis;
    private final int[] loginFails = new int[FileManager.MAX_USERS];
    private final long[] loginLockEnd = new long[FileManager.MAX_USERS];

    /**
     * Logs in: returns the staff member, or throws ValidationException("Login failed") for a wrong PIN,
     * unknown ID, inactive account or locked ID alike (nothing tells them apart). The third wrong
     * attempt locks the account for 60 s (a correct PIN is refused meanwhile); a correct login resets the count.
     */
    public synchronized Staff login(String staffId, String pin) throws ValidationException {
        String key = staffId == null ? "" : staffId.trim();
        long now = clock.getAsLong();
        int t = -1;
        for (int i = 0; i < staffCount; i++) if (staffList[i] != null && staffList[i].getStaffId().equalsIgnoreCase(key)) { t = i; break; }
        if (t < 0) throw new ValidationException("Login failed");
        if (loginLockEnd[t] > now) throw new ValidationException("Login failed");
        loginLockEnd[t] = 0;
        Staff found = staffList[t];
        if (found.isActive() && pin != null && found.verifyPin(pin.trim())) {
            loginFails[t] = 0;
            return found;
        }
        if (++loginFails[t] >= LOGIN_TRIES) { loginFails[t] = 0; loginLockEnd[t] = now + LOCK_MILLIS; }
        throw new ValidationException("Login failed");
    }

    // =========================================================================
    // PERMISSIONS (spec 4.4-4.6)
    // =========================================================================

    /** Refuses with nothing changed unless this active staff member's role may do the action (see Staff.menuItems). */
    static void require(Staff staff, String action) throws ValidationException {
        if (staff == null || !staff.isActive() || !staff.can(action))
            throw new ValidationException("forbidden", "Your role is not allowed to do this.");
    }

    // =========================================================================
    // STAFF MANAGEMENT (spec A2, administrator only)
    // =========================================================================

    /** One row per account: id, name, role, status. Never the PIN. */
    public synchronized String[][] staffRows(Staff admin) throws ValidationException {
        require(admin, "staff");
        String[][] rows = new String[staffCount][];
        for (int i = 0; i < staffCount; i++) rows[i] = new String[]{staffList[i].getStaffId(), staffList[i].getName(), staffList[i].getRole(), staffList[i].getStatus()};
        return rows;
    }

    /** A users.txt that was cut at 50 lines must not be saved over: the lines beyond it would be lost. */
    private void requireUsersComplete() throws ValidationException {
        if (fileManager.isUsersTruncated())
            throw new ValidationException("users.txt has more than " + FileManager.MAX_USERS + " accounts, so staff changes are blocked. Fix the file first.");
    }

    private static void checkPins(String pin1, String pin2) throws ValidationException {
        if (pin1 == null || !pin1.matches("[0-9]{4}")) throw new ValidationException("The PIN must be exactly 4 digits.");
        if (!pin1.equals(pin2)) throw new ValidationException("The two PINs do not match.");
    }

    private Staff staffById(String id) throws ValidationException {
        String want = id == null ? "" : id.trim();
        for (int i = 0; i < staffCount; i++) if (staffList[i].getStaffId().equalsIgnoreCase(want)) return staffList[i];
        throw new ValidationException("No staff account " + want + ".");
    }

    /**
     * Adds an account: name 2-40 characters with no | and no 9+ digit run, role PHARMACIST / MANAGER / ADMIN,
     * PIN of 4 digits entered twice. The ID is the role letter (S, M, A) plus the highest existing number
     * of that letter + 1 (first ones S101, M201, A301, as in the demo data). Maximum 50 accounts ("full").
     * Saved at once; if the save fails the account is removed again and the IOException is thrown.
     */
    public synchronized Staff addStaff(Staff admin, String name, String role, String pin1, String pin2) throws ValidationException, IOException {
        require(admin, "staff");
        requireUsersComplete();
        String n = name == null ? "" : name.trim();
        if (n.length() < 2 || n.length() > 40) throw new ValidationException("The name must be 2 to 40 characters.");
        if (n.indexOf('|') >= 0) throw new ValidationException("The name cannot contain |.");
        for (int i = 0; i < n.length(); i++) if (Character.isISOControl(n.charAt(i))) throw new ValidationException("The name cannot contain line breaks or control characters.");
        if (n.toLowerCase().startsWith("<html")) throw new ValidationException("Enter a plain name."); // Swing would render it
        try { ClinicalValidator.requireNoLongNumber(n); }
        catch (ValidationException e) { throw new ValidationException(e.getCode(), "Remove the long number from the name."); }
        String r = role == null ? "" : role.trim().toUpperCase();
        if (!r.equals("PHARMACIST") && !r.equals("MANAGER") && !r.equals("ADMIN")) throw new ValidationException("The role must be PHARMACIST, MANAGER or ADMIN.");
        checkPins(pin1, pin2);
        if (staffCount >= FileManager.MAX_USERS) throw new ValidationException("full", "The staff list is full (maximum " + FileManager.MAX_USERS + " accounts).");
        char letter = r.equals("PHARMACIST") ? 'S' : r.equals("MANAGER") ? 'M' : 'A';
        int top = letter == 'S' ? 100 : letter == 'M' ? 200 : 300;
        for (int i = 0; i < staffCount; i++) {
            String sid = staffList[i].getStaffId();
            if (sid.length() > 1 && Character.toUpperCase(sid.charAt(0)) == letter && sid.substring(1).matches("[0-9]{1,6}"))
                top = Math.max(top, Integer.parseInt(sid.substring(1)));
        }
        String id = letter + String.valueOf(top + 1);
        Staff s = r.equals("PHARMACIST") ? new Pharmacist(id, n, pin1) : r.equals("MANAGER") ? new PharmacyManager(id, n, pin1) : new Administrator(id, n, pin1);
        if (staffList.length <= staffCount) staffList = java.util.Arrays.copyOf(staffList, staffCount + 10);
        staffList[staffCount++] = s;
        try {
            fileManager.saveUsers(staffList, staffCount);
        } catch (IOException e) {
            staffList[--staffCount] = null;
            throw e;
        }
        return s;
    }

    /**
     * Deactivates (active=false) or reactivates an account. Never yourself, and at least one ACTIVE
     * administrator must remain. Accounts are never deleted. Saved at once; a failed save puts the status back.
     */
    public synchronized void setStaffActive(Staff admin, String staffId, boolean active) throws ValidationException, IOException {
        require(admin, "staff");
        requireUsersComplete();
        Staff s = staffById(staffId);
        if (!active) {
            if (s.getStaffId().equalsIgnoreCase(admin.getStaffId())) throw new ValidationException("You cannot deactivate your own account.");
            if (s.isActive() && s instanceof Administrator) {
                int others = 0;
                for (int i = 0; i < staffCount; i++) if (staffList[i] != s && staffList[i] instanceof Administrator && staffList[i].isActive()) others++;
                if (others == 0) throw new ValidationException("At least one active administrator must remain.");
            }
        }
        String old = s.getStatus();
        s.setStatus(active ? "ACTIVE" : "INACTIVE");
        try {
            fileManager.saveUsers(staffList, staffCount);
        } catch (IOException e) {
            s.setStatus(old);
            throw e;
        }
    }

    /**
     * Sets a new PIN (4 digits entered twice) for another account. Staff cannot change their own PIN and
     * there is no such method for them; an administrator resetting their own PIN is refused too.
     */
    public synchronized void resetPin(Staff admin, String staffId, String pin1, String pin2) throws ValidationException, IOException {
        require(admin, "staff");
        requireUsersComplete();
        Staff s = staffById(staffId);
        if (s.getStaffId().equalsIgnoreCase(admin.getStaffId())) throw new ValidationException("Staff cannot change their own PIN. Ask another administrator.");
        checkPins(pin1, pin2);
        String old = s.pin;
        s.pin = pin1;
        try {
            fileManager.saveUsers(staffList, staffCount);
        } catch (IOException e) {
            s.pin = old;
            throw e;
        }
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
    public synchronized String generateSlipId() {
        String prefix = branchId + "-RET-";
        int max = 0;
        for (int i = 0; i < returnCount; i++) max = Math.max(max, suffixOf(returns[i].getSlipId(), prefix));
        return String.format("%s%04d", prefix, max + 1);
    }

    public synchronized String generateManifestId() {
        String prefix = branchId + "-MAN-";
        int max = 0;
        for (int i = 0; i < pickupCount; i++) max = Math.max(max, suffixOf(pickups[i].getManifestId(), prefix));
        // an existing manifest file also uses up its number, so it is never overwritten
        while (manifestFile(String.format("%s%04d", prefix, max + 1)).exists()) max++;
        return String.format("%s%04d", prefix, max + 1);
    }

    private File manifestFile(String manifestId) {
        return new File(fileManager.getReportsDir() + "manifest_" + manifestId + ".txt");
    }

    public synchronized String generateIncidentId() {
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

    public synchronized CollectionContainer findContainer(String id) {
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
    public synchronized VisitPlan planVisit(BuiltRecord[] records, String date) throws ContainerFullException {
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
    public synchronized void applyPlan(VisitPlan plan) throws ContainerFullException {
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
    public synchronized CollectionContainer sealContainer(Staff staff, String id, String date) throws ValidationException, ContainerFullException, IOException {
        require(staff, "seal");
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
    public synchronized String fillWarning() {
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
    public synchronized VisitPlan previewVisit(Staff staff, PendingReturn visit, LocalDate date) throws ValidationException, ContainerFullException {
        require(staff, "complete");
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
     * Completes a pending visit, or a walk-in the pharmacist built (visit number empty; it keeps any number
     * counselling already gave it). The visit object is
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
    public synchronized VisitResult completeVisit(PendingReturn visit, Staff staff, LocalDate date, SafetyChecks checks,
                                     boolean noticeAcknowledged, boolean counselled, boolean aiUsed,
                                     String incidentNote, ReplacementConfirmer confirm)
            throws ValidationException, SafetyGateException, ContainerFullException, IOException {
        require(staff, "complete");
        aiUsed = aiUsed && counselled && visit.getGroupCount() > 0; // AI questions belong to counselling about pens (spec P4)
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
            try { visitNo = walkInNumber(visit, date); }
            catch (ValidationException e) { visitNo = null; fileManager.addWarning("The walk-in was saved but could not be given a visit number."); }
        }
        return new VisitResult(visitNo, outR, outI, plan);
    }

    /** Cancels a pending visit: deletes it from pending.txt; nothing else changes (spec P6). */
    public synchronized void cancelVisit(Staff staff, String visitNo, LocalDate date) throws ValidationException {
        require(staff, "cancel");
        String day = date.toString();
        if (visitNo == null || fileManager.findPending(visitNo, day) == null) throw new ValidationException("No pending visit found.");
        if (!fileManager.removePending(visitNo, day)) throw new ValidationException("server", "Could not cancel the visit. Nothing was changed.");
        unmarkRecorded(day, visitNo);
    }

    /** Today's pending visits, oldest first. */
    public synchronized PendingReturn[] pendingVisits(Staff staff, LocalDate date) throws ValidationException {
        require(staff, "complete");
        return fileManager.loadPending(new int[1], date.toString());
    }

    public synchronized PendingReturn pendingVisit(Staff staff, String visitNo, LocalDate date) throws ValidationException {
        require(staff, "complete");
        PendingReturn p = visitNo == null ? null : fileManager.findPending(visitNo, date.toString());
        if (p == null) throw new ValidationException("No pending visit found.");
        return p;
    }

    /** Every container, of any status. */
    public synchronized CollectionContainer[] containerList(Staff staff) throws ValidationException {
        require(staff, "containers");
        return java.util.Arrays.copyOf(containers, containerCount);
    }

    // =========================================================================
    // VOID AND SEARCH (spec 5.5, 5.6)
    // =========================================================================

    private int indexOfSlip(String slipId) {
        if (slipId == null) return -1;
        for (int i = 0; i < returnCount; i++) if (returns[i].getSlipId().equalsIgnoreCase(slipId.trim())) return i;
        return -1;
    }

    /** The bin a record put items in; it must still be ACTIVE for a void. Null when the record used none. */
    private CollectionContainer binFor(String id, int items) throws ValidationException {
        if (items <= 0 || id == null || "N/A".equals(id)) return null;
        CollectionContainer c = findContainer(id);
        if (c == null) throw new ValidationException("Container " + id + " was not found, so this return cannot be voided.");
        if (!"ACTIVE".equalsIgnoreCase(c.getStatus()))
            throw new ValidationException("Container " + id + " is " + c.getStatus() + ", so this return can no longer be voided.");
        if (c.getCurrentCount() < items)
            throw new ValidationException("Container " + id + " holds fewer items than this return added; it cannot be voided.");
        return c;
    }

    /**
     * Voids a saved return: action becomes VOIDED (all 15 fields kept, never deleted), its items leave its
     * bins (table 5.2, counted from needleCount / penBodyCount / needleAttached) and a VOID incident
     * (slip, staff, cause) is added. Refused with nothing changed when the slip is unknown, already
     * voided, a bin of the record is not ACTIVE, or the cause is empty, over 140 characters or has a
     * 9+ digit run (line breaks become spaces, | becomes /). Containers, returns and incidents are saved
     * together; if that fails memory is put back and the IOException is thrown.
     */
    public synchronized ReturnRecord voidReturn(String slipId, Staff staff, String cause, LocalDate date) throws ValidationException, IOException {
        require(staff, "void");
        int idx = indexOfSlip(slipId);
        if (idx < 0) throw new ValidationException("No return found with slip ID " + (slipId == null ? "" : slipId.trim()) + ".");
        ReturnRecord old = returns[idx];
        if (old.isVoided()) throw new ValidationException(old.getSlipId() + " is already voided.");
        String why = cause == null ? "" : cause.replace('\r', ' ').replace('\n', ' ').replace('|', '/').trim();
        if (why.isEmpty()) throw new ValidationException("Enter the cause of the void.");
        ClinicalValidator.requireNoLongNumber(why);
        if (why.length() > 140) throw new ValidationException("Keep the cause to 140 characters.");
        if (staff == null || date == null) throw new ValidationException("A staff member and a date are needed to void.");
        CollectionContainer sharps = binFor(old.getSharpsContainerId(), old.sharpsItems());
        CollectionContainer pen = binFor(old.getPenBodyContainerId(), old.penBodyItems());
        if (incidentCount >= MAX_INCIDENTS) throw new ValidationException("full", "The incidents list is full (maximum " + MAX_INCIDENTS + ").");

        Snap snap = snapshot();
        int incidents0 = incidentCount;
        try {
            if (sharps != null) sharps.currentCount -= old.sharpsItems();
            if (pen != null) pen.currentCount -= old.penBodyItems();
            returns[idx] = old.voided();
            addIncident(new IncidentRecord(generateIncidentId(), date.toString(), old.getSlipId(), "VOID", staff.getStaffId(), why));
            saveAll();
            return returns[idx];
        } catch (ContainerFullException | IOException | RuntimeException e) {
            restore(snap);
            returns[idx] = old;
            while (incidentCount > incidents0) incidents[--incidentCount] = null;
            if (e instanceof ContainerFullException) throw new ValidationException("full", e.getMessage());
            if (e instanceof IOException) throw (IOException) e;
            throw (RuntimeException) e;
        }
    }

    /**
     * Search (spec 5.6). Every argument may be null or empty (then it is not used); all that are given must match.
     * slip: a full id or the last number ("15" is this branch's -RET-0015, leading zeros allowed).
     * from / to: yyyy-MM-dd; from alone is a single day; to without from is refused; to before from is refused.
     * reason: one of the five reasons. Needle-only records (reason N/A) never match a reason.
     * Newest first (date, then slip id), 10 per page; page is 0-based and kept inside the range.
     */
    public synchronized SearchPage searchReturns(Staff staff, String slip, String from, String to, String reason, int page) throws ValidationException {
        require(staff, "search");
        String wantSlip = null;
        if (slip != null && !slip.trim().isEmpty()) wantSlip = normaliseSlip(slip.trim());
        LocalDate d1 = parseDay(from, "start date"), d2 = parseDay(to, "end date");
        if (d1 == null && d2 != null) throw new ValidationException("Enter a start date too.");
        if (d1 != null && d2 != null && d2.isBefore(d1)) throw new ValidationException("The end date is before the start date.");
        String lo = d1 == null ? null : d1.toString(), hi = d1 == null ? null : (d2 == null ? lo : d2.toString());
        String wantReason = null;
        if (reason != null && !reason.trim().isEmpty()) {
            wantReason = reason.trim().toUpperCase();
            boolean known = false;
            for (int i = 0; i < PendingReturn.REASONS.length; i++) if (PendingReturn.REASONS[i].equals(wantReason)) known = true;
            if (!known) throw new ValidationException("Unknown reason \"" + reason.trim() + "\".");
        }

        int[] hit = new int[returnCount];
        int n = 0;
        for (int i = 0; i < returnCount; i++) {
            ReturnRecord r = returns[i];
            if (wantSlip != null && !r.getSlipId().equalsIgnoreCase(wantSlip)) continue;
            if (lo != null && (r.getDate().compareTo(lo) < 0 || r.getDate().compareTo(hi) > 0)) continue;
            if (wantReason != null && !r.getReason().equals(wantReason)) continue;
            hit[n++] = i;
        }
        // insertion sort, newest first: date, then slip id (same width), then position
        for (int i = 1; i < n; i++) {
            int v = hit[i], j = i - 1;
            while (j >= 0 && newer(v, hit[j])) { hit[j + 1] = hit[j]; j--; }
            hit[j + 1] = v;
        }
        int pages = (n + SearchPage.PAGE_SIZE - 1) / SearchPage.PAGE_SIZE;
        int p = Math.max(0, Math.min(page, pages - 1));
        int start = p * SearchPage.PAGE_SIZE, len = Math.max(0, Math.min(SearchPage.PAGE_SIZE, n - start));
        ReturnRecord[] rows = new ReturnRecord[len];
        for (int i = 0; i < len; i++) rows[i] = returns[hit[start + i]];
        return new SearchPage(rows, p, pages, n);
    }

    private boolean newer(int a, int b) {
        int c = returns[a].getDate().compareTo(returns[b].getDate());
        if (c == 0) c = returns[a].getSlipId().compareTo(returns[b].getSlipId());
        if (c == 0) c = Integer.compare(a, b);
        return c > 0;
    }

    private static LocalDate parseDay(String s, String what) throws ValidationException {
        if (s == null || s.trim().isEmpty()) return null;
        try { return LocalDate.parse(s.trim()); }
        catch (java.time.format.DateTimeParseException e) { throw new ValidationException("The " + what + " must be a real date as yyyy-MM-dd."); }
    }

    /** "15", "0015" or "B101-RET-0015" to the full slip id; anything else is refused. */
    private String normaliseSlip(String s) throws ValidationException {
        String prefix = branchId + "-RET-";
        String digits = s.regionMatches(true, 0, prefix, 0, prefix.length()) ? s.substring(prefix.length()) : s;
        boolean ok = !digits.isEmpty() && digits.length() <= 9;
        for (int i = 0; ok && i < digits.length(); i++) if (!Character.isDigit(digits.charAt(i))) ok = false;
        int num = ok ? Integer.parseInt(digits) : 0;
        if (!ok || num < 1 || num > 9999) throw new ValidationException("Enter a slip ID such as " + prefix + "0015, or just the number 15.");
        return String.format("%s%04d", prefix, num);
    }

    /** All 15 fields of one return plus the incidents with its slip id. */
    public synchronized ReturnDetail returnDetail(Staff staff, String slipId) throws ValidationException {
        require(staff, "search");
        int idx = indexOfSlip(slipId);
        if (idx < 0) throw new ValidationException("No return found with slip ID " + (slipId == null ? "" : slipId.trim()) + ".");
        String slip = returns[idx].getSlipId();
        int n = 0;
        for (int i = 0; i < incidentCount; i++) if (incidents[i].getSlipId().equalsIgnoreCase(slip)) n++;
        IncidentRecord[] out = new IncidentRecord[n];
        n = 0;
        for (int i = 0; i < incidentCount; i++) if (incidents[i].getSlipId().equalsIgnoreCase(slip)) out[n++] = incidents[i];
        return new ReturnDetail(returns[idx], out);
    }

    // =========================================================================
    // PICKUP, CONSIGNMENT MANIFEST AND HISTORY (spec M3, M4)
    // =========================================================================

    /**
     * Records one contractor pickup of one or more SEALED bins of one type under one manifest id: the bins
     * become COLLECTED, one pickups.txt line per bin copies its item count, and
     * reports/manifest_&lt;id&gt;.txt is written. date: yyyy-MM-dd, null or blank means today; not after today
     * and not before any chosen bin's sealed date. contractor: | becomes /, line breaks become spaces,
     * then 1-60 characters with no 9+ digit run. Refused input throws ValidationException with nothing
     * changed; a failed write puts memory back, leaves no manifest and throws IOException. No undo.
     */
    public synchronized ManifestReport recordPickup(String[] containerIds, String date, String contractor, Staff staff, LocalDate today)
            throws ValidationException, IOException {
        require(staff, "pickup");
        if (staff == null || today == null) throw new ValidationException("A staff member and a date are needed to record a pickup.");
        if (containerIds == null || containerIds.length == 0) throw new ValidationException("Select at least one sealed container.");
        LocalDate day = parseDay(date, "pickup date");
        if (day == null) day = today;
        if (day.isAfter(today)) throw new ValidationException("The pickup date cannot be in the future.");

        CollectionContainer[] bins = new CollectionContainer[containerIds.length];
        for (int i = 0; i < containerIds.length; i++) {
            CollectionContainer c = findContainer(containerIds[i]);
            if (c == null) throw new ValidationException("Container " + containerIds[i] + " not found.");
            for (int j = 0; j < i; j++) if (bins[j] == c) throw new ValidationException("Container " + c.getContainerId() + " is selected twice.");
            if (!"SEALED".equalsIgnoreCase(c.getStatus()))
                throw new ValidationException("Container " + c.getContainerId() + " is " + c.getStatus() + "; only SEALED containers can be picked up.");
            if (i > 0 && !c.getType().equals(bins[0].getType())) throw new ValidationException("Select containers of one type only.");
            LocalDate sealed = null; // an old file may hold "-" for a sealed bin: then there is nothing to compare
            try { sealed = LocalDate.parse(c.getSealedDate()); } catch (java.time.format.DateTimeParseException ignored) { }
            if (sealed != null && day.isBefore(sealed))
                throw new ValidationException("The pickup date is before " + c.getContainerId() + " was sealed (" + sealed + ").");
            bins[i] = c;
        }

        String who = contractor == null ? "" : contractor.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ').replace('|', '/').trim();
        if (who.toLowerCase().startsWith("<html")) throw new ValidationException("Enter a plain contractor name."); // Swing would render it
        if (who.isEmpty() || who.length() > 60) throw new ValidationException("Enter a contractor name of 1 to 60 characters.");
        try { ClinicalValidator.requireNoLongNumber(who); }
        catch (ValidationException e) { throw new ValidationException(e.getCode(), "Remove the long number from the contractor name."); }
        if (pickupCount + bins.length > MAX_PICKUPS) throw new ValidationException("full", "The pickups list is full (maximum " + MAX_PICKUPS + ").");

        String manifestId = generateManifestId();
        File file = manifestFile(manifestId);
        Snap snap = snapshot();
        int pickups0 = pickupCount;
        boolean written = false;
        try {
            PickupRecord[] lines = new PickupRecord[bins.length];
            for (int i = 0; i < bins.length; i++) {
                lines[i] = new PickupRecord(manifestId, bins[i].getContainerId(), bins[i].getType(),
                        day.toString(), who, staff.getStaffId(), bins[i].getCurrentCount());
                bins[i].markCollected();
                addPickup(lines[i]);
            }
            ManifestReport report = new ManifestReport("REP-" + manifestId, branchId, lines, bins);
            report.saveToFile(file.getPath());
            written = true;
            saveAll();
            return report;
        } catch (ContainerFullException | IOException | RuntimeException e) {
            restore(snap);
            while (pickupCount > pickups0) pickups[--pickupCount] = null;
            if (written && !file.delete()) fileManager.addWarning("Delete " + file.getName() + " by hand: its pickup was not recorded.");
            if (e instanceof ContainerFullException) throw new ValidationException("full", e.getMessage());
            if (e instanceof IOException) throw (IOException) e;
            throw (RuntimeException) e;
        }
    }

    /** The bins that can be picked up now. */
    public synchronized CollectionContainer[] sealedContainers() {
        CollectionContainer[] out = new CollectionContainer[containerCount];
        int n = 0;
        for (int i = 0; i < containerCount; i++) if ("SEALED".equalsIgnoreCase(containers[i].getStatus())) out[n++] = containers[i];
        return java.util.Arrays.copyOf(out, n);
    }

    /** One row per manifest, newest first (date, then manifest id); each row holds that manifest's lines. */
    public synchronized PickupRecord[][] pickupHistory(Staff staff) throws ValidationException {
        require(staff, "history");
        return history();
    }

    /** How many manifests there are (the administrator KPI needs the count only). */
    public synchronized int manifestCount() { return history().length; }

    private PickupRecord[][] history() {
        PickupRecord[][] out = new PickupRecord[pickupCount][];
        int n = 0;
        for (int i = 0; i < pickupCount; i++) {
            boolean seen = false;
            for (int j = 0; j < n; j++) if (out[j][0].getManifestId().equalsIgnoreCase(pickups[i].getManifestId())) seen = true;
            if (!seen) out[n++] = linesOf(pickups[i].getManifestId());
        }
        for (int i = 1; i < n; i++) { // insertion sort
            PickupRecord[] v = out[i];
            int j = i - 1;
            while (j >= 0 && newerPickup(v[0], out[j][0])) { out[j + 1] = out[j]; j--; }
            out[j + 1] = v;
        }
        return java.util.Arrays.copyOf(out, n);
    }

    private static boolean newerPickup(PickupRecord a, PickupRecord b) {
        int c = a.getDate().compareTo(b.getDate());
        if (c == 0) c = a.getManifestId().compareTo(b.getManifestId());
        return c > 0;
    }

    private PickupRecord[] linesOf(String manifestId) {
        PickupRecord[] out = new PickupRecord[pickupCount];
        int n = 0;
        for (int i = 0; i < pickupCount; i++) if (pickups[i].getManifestId().equalsIgnoreCase(manifestId)) out[n++] = pickups[i];
        return java.util.Arrays.copyOf(out, n);
    }

    /** The saved manifest file's text; rebuilt from pickups.txt when there is no file (older records). */
    public synchronized String manifestText(Staff staff, String manifestId) throws ValidationException, IOException {
        require(staff, "history");
        PickupRecord[] lines = linesOf(manifestId == null ? "" : manifestId.trim());
        if (lines.length == 0) throw new ValidationException("No manifest found with ID " + manifestId + ".");
        File f = manifestFile(lines[0].getManifestId());
        // The id comes from pickups.txt: only a well-formed one may be turned into a file path.
        if (lines[0].getManifestId().matches("[A-Za-z0-9-]+") && f.isFile()) return new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        CollectionContainer[] bins = new CollectionContainer[lines.length];
        for (int i = 0; i < lines.length; i++) bins[i] = findContainer(lines[i].getContainerId());
        return new ManifestReport("REP-" + lines[0].getManifestId(), branchId, lines, bins).generate();
    }

    /** Distinct contractor names from the history, most recent first (case is ignored when comparing). */
    public synchronized String[] contractorNames() {
        PickupRecord[][] history = history();
        String[] out = new String[history.length];
        int n = 0;
        for (int i = 0; i < history.length; i++) {
            String name = history[i][0].getContractor();
            boolean seen = name.isEmpty();
            for (int j = 0; j < n; j++) if (out[j].equalsIgnoreCase(name)) seen = true;
            if (!seen) out[n++] = name;
        }
        return java.util.Arrays.copyOf(out, n);
    }

    public synchronized String[] contractorNames(Staff staff) throws ValidationException {
        require(staff, "history");
        return contractorNames();
    }

    // =========================================================================
    // REPORT GENERATION
    // =========================================================================

    /** The report month as YYYY-MM: blank means the current month; a bad or future month is refused. */
    public static String reportMonth(String input, LocalDate today) throws ValidationException {
        String s = input == null ? "" : input.trim();
        String current = today.toString().substring(0, 7);
        if (s.isEmpty()) return current;
        if (!s.matches("\\d{4}-(0[1-9]|1[0-2])")) throw new ValidationException("Enter the month as YYYY-MM.");
        if (s.compareTo(current) > 0) throw new ValidationException("That month is in the future.");
        return s;
    }

    /** Builds the monthly report (spec M6). Nothing is written: save it with the file manager's saveReport. */
    public synchronized MonthlyReport monthlyReport(Staff staff, String month, LocalDate today) throws ValidationException {
        require(staff, "report");
        String m = reportMonth(month, today);
        if (!m.equals(today.toString().substring(0, 7)) && !hasData(m)) throw new ValidationException("No records for " + m + ".");
        return new MonthlyReport("REP-M-" + branchId + "-" + m.replace("-", ""), today.toString(), branchId, m,
                returns, returnCount, incidents, incidentCount, pickups, pickupCount, containers, containerCount,
                costPerPen, costIsDefault);
    }

    private boolean hasData(String month) {
        for (int i = 0; i < returnCount; i++) if (returns[i].getDate().startsWith(month)) return true;
        for (int i = 0; i < incidentCount; i++) if (incidents[i].getDate().startsWith(month)) return true;
        for (int i = 0; i < pickupCount; i++) if (pickups[i].getDate().startsWith(month)) return true;
        return false;
    }

    /** The text of this branch's export file for one month. */
    public synchronized String exportText(Staff staff, String month, LocalDate today) throws ValidationException {
        require(staff, "export");
        return FileManager.exportText(reportMonth(month, today), returns, returnCount, branchId);
    }

    /** Writes the export file for one month and returns its path; code "exists" unless overwrite. */
    public synchronized String exportMonth(Staff staff, String month, LocalDate today, boolean overwrite) throws ValidationException, IOException {
        require(staff, "export");
        return fileManager.exportConsolidation(reportMonth(month, today), returns, returnCount, branchId, overwrite);
    }

    /** Consolidation report over the named files of the imports folder (spec M7). Changes no data and writes nothing. */
    public synchronized ConsolidatedReport consolidationReport(Staff staff, String month, String[] fileNames, LocalDate today) throws ValidationException {
        require(staff, "export");
        String m = reportMonth(month, today);
        if (fileNames.length > ConsolidatedReport.MAX_FILES)
            throw new ValidationException("Choose at most " + ConsolidatedReport.MAX_FILES + " import files.");
        FileManager.ImportFile[] files = new FileManager.ImportFile[fileNames.length];
        for (int i = 0; i < fileNames.length; i++) files[i] = fileManager.readImport(fileNames[i], m);
        return new ConsolidatedReport("REP-C-" + branchId + "-" + m.replace("-", ""), today.toString(), branchId, m,
                returns, returnCount, files, costPerPen, costIsDefault);
    }

    /** What reportSummary and healthSummary show: the checked AI text, or null when the summary is unavailable. */
    public static class Summary {
        public final String text;
        /** "" or why the AI log could not be written. */
        public final String warning;
        /** The figures the AI was given, with an accepted health summary only; otherwise null. */
        public final String figures;
        Summary(String text, String warning, String figures) { this.text = text; this.warning = warning; this.figures = figures; }
    }

    /**
     * The manager's AI summary of the monthly report (files null) or of the consolidation of those import files,
     * built again from the current data. Logs the shown reply, the rejection or the failure; writes no report.
     * Deliberately not synchronized: only the figures are taken under the lock, the AI call can take seconds.
     */
    public Summary reportSummary(Staff staff, String month, String[] files, LocalDate today) throws ValidationException {
        ReportSummary input;
        synchronized (this) { // each report method checks the role
            input = files == null ? monthlyReport(staff, month, today).summaryInput()
                    : consolidationReport(staff, month, files, today).summaryInput();
        }
        return askSummary(input);
    }

    /**
     * The administrator's AI summary of the current key figures and data file line counts. Logged like
     * reportSummary; changes no record. Not synchronized for the same reason.
     */
    public Summary healthSummary(Staff admin, LocalDate today) throws ValidationException {
        ReportSummary input;
        synchronized (this) { // kpis checks the role
            input = ReportSummary.health(kpis(admin, today), integrityRows(admin));
        }
        return askSummary(input);
    }

    private Summary askSummary(ReportSummary input) {
        String text = null, logged;
        try {
            String reply = aiHelper.ask(input.prompt());
            try {
                logged = text = input.check(reply);
            } catch (AIServiceException rejected) {
                logged = "REJECTED: " + rejected.getMessage() + " Summary not shown.\n"
                        + (reply.length() > MAX_LOGGED_REPLY ? reply.substring(0, MAX_LOGGED_REPLY) : reply);
            }
        } catch (AIServiceException failed) {
            logged = "FAILED: " + failed.getMessage() + " Summary not shown."; // AIHelper keeps keys and error bodies out
        }
        String warning = "";
        try {
            fileManager.appendAiLog(java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                    "SUMMARY", input.label, logged);
        } catch (IOException e) {
            warning = "The AI audit log could not be saved.";
        }
        return new Summary(text, warning, text == null ? null : input.shownFigures());
    }

    /** The files waiting in the imports folder. */
    public synchronized String[] importNames(Staff staff) throws ValidationException {
        require(staff, "export");
        return fileManager.importFileNames();
    }

    // =========================================================================
    // ADMINISTRATOR VIEWS (spec A1, A3-A5)
    // =========================================================================

    /** The current month's figures, today's waiting visits and the ACTIVE containers (spec A1). */
    public static class Kpis {
        public String month;
        public int records, pens, looseNeedles, incidents, voided, aiReplies, aiFailures, pendingVisits;
        public CollectionContainer[] activeContainers;
    }

    public synchronized Kpis kpis(Staff staff, LocalDate today) throws ValidationException {
        require(staff, "kpi");
        Kpis k = new Kpis();
        k.month = today.toString().substring(0, 7);
        MonthlyReport.Totals t = new MonthlyReport.Totals();
        for (int i = 0; i < returnCount; i++) if (returns[i].getDate().startsWith(k.month)) t.add(returns[i]);
        k.records = t.records; k.pens = t.pens; k.looseNeedles = t.looseNeedles; k.voided = t.voided;
        for (int i = 0; i < incidentCount; i++)
            if (incidents[i].getDate().startsWith(k.month) && incidents[i].isCounted(returns, returnCount)) k.incidents++;
        int[] n = new int[1];
        FileManager.AiLogEntry[] logs = fileManager.loadAiLogs(n);
        for (int i = 0; i < n[0]; i++) {
            if (!logs[i].timestamp.startsWith(k.month)) continue;
            if (logs[i].reply.startsWith("FAILED:") || logs[i].reply.startsWith("REJECTED:")) k.aiFailures++;
            else if (!logs[i].reply.startsWith("FIXED:")) k.aiReplies++; // FIXED: our own urgent or referral text
        }
        k.pendingVisits = fileManager.loadPending(new int[1], today.toString()).length;
        CollectionContainer[] act = new CollectionContainer[containerCount];
        int a = 0;
        for (int i = 0; i < containerCount; i++) if ("ACTIVE".equalsIgnoreCase(containers[i].getStatus())) act[a++] = containers[i];
        k.activeContainers = java.util.Arrays.copyOf(act, a);
        return k;
    }

    /** The whole AI log, newest first (spec A3). */
    public synchronized FileManager.AiLogEntry[] aiLog(Staff staff) throws ValidationException {
        require(staff, "ailog");
        int[] n = new int[1];
        FileManager.AiLogEntry[] logs = fileManager.loadAiLogs(n);
        FileManager.AiLogEntry[] out = new FileManager.AiLogEntry[n[0]];
        for (int i = 0; i < n[0]; i++) out[i] = logs[n[0] - 1 - i];
        return out;
    }

    /** One row per data file: name, valid lines, skipped lines (spec A4). */
    public synchronized String[][] integrityRows(Staff staff) throws ValidationException {
        require(staff, "integrity");
        String[] files = {"users.txt", "containers.txt", "returns.txt", "pickups.txt", "incidents.txt", "ai_log.txt"};
        int[][] valid = new int[files.length][1];
        fileManager.loadUsers(valid[0]);
        fileManager.loadContainers(valid[1]);
        fileManager.loadReturns(valid[2]);
        fileManager.loadPickups(valid[3]);
        fileManager.loadIncidents(valid[4]);
        fileManager.loadAiLogs(valid[5]);
        String[][] rows = new String[files.length][];
        for (int i = 0; i < files.length; i++)
            rows[i] = new String[]{files[i], String.valueOf(valid[i][0]), String.valueOf(Math.max(0, fileManager.countLines(files[i]) - valid[i][0]))};
        return rows;
    }

    /** config.txt as key / value pairs, read only. Secret values are never returned, not even in part. */
    public synchronized String[][] configRows(Staff staff) throws ValidationException {
        require(staff, "config");
        String[] keys = fileManager.getConfigKeys(), values = fileManager.getConfigValues();
        String[][] rows = new String[keys.length][];
        for (int i = 0; i < keys.length; i++) {
            boolean secret = keys[i].toUpperCase().matches(".*(KEY|SECRET|TOKEN|PASSWORD|PIN).*");
            rows[i] = new String[]{keys[i], !secret ? values[i] : values[i].isEmpty() ? "" : "(hidden)"};
        }
        return rows;
    }

    // =========================================================================
    // SAVERS
    // =========================================================================

    public synchronized void saveContainers() throws IOException {
        fileManager.saveContainers(containers, containerCount);
    }

    /** Saves all four data files together; throws if any write fails (the files are then unchanged). */
    public synchronized void saveAll() throws IOException {
        fileManager.saveAll(containers, containerCount, returns, returnCount, incidents, incidentCount, pickups, pickupCount);
    }

    // Getters for UI layer
    public FileManager getFileManager() { return fileManager; }
    AIHelper getAiHelper() { return aiHelper; }

    /** What counselVisit shows: the AI's 3 questions, or the checklist (needles only, AI failed or reply rejected). */
    public static class Counselling {
        public final boolean fromAi;
        public final String[] lines;
        /** "" or why the AI log could not be written. */
        public final String warning;
        Counselling(boolean fromAi, String[] lines, String warning) { this.fromAi = fromAi; this.lines = lines; this.warning = warning; }
    }

    private static final int MAX_LOGGED_REPLY = 2000;

    /** The walk-in's visit number, from the same daily counter as patient visits; allocated on first need. */
    private synchronized String walkInNumber(PendingReturn visit, LocalDate today) throws ValidationException {
        PendingReturn.WalkIn w = visit.walkIn;
        if (!today.toString().equals(w.day)) {
            w.no = fileManager.nextVisitNumber(today.toString());
            w.day = today.toString();
        }
        return w.no;
    }

    /**
     * The one counselling method for every frontend (pharmacist only, spec P4): asks the AI about all groups
     * of the visit (codes and counts only) and logs the shown reply, the rejection or the failure. A
     * needle-only visit gets the checklist without an AI call. A walk-in is given its visit number here; if that
     * cannot be saved, the checklist comes back with a warning and the AI is not asked.
     * Deliberately not synchronized: the AI call can take seconds.
     */
    public Counselling counselVisit(Staff staff, PendingReturn visit, LocalDate today) throws ValidationException {
        require(staff, "counselling");
        // only checked codes and a real visit number may reach the AI and its log (spec 5.7)
        visit.validate(today);
        if (!visit.getVisitNo().isEmpty() && fileManager.findPending(visit.getVisitNo(), today.toString()) == null)
            throw new ValidationException("No pending visit found.");
        if (visit.isNeedleOnly()) return new Counselling(false, AIHelper.getHardcodedChecklist(), "");
        String no;
        try {
            no = visit.getVisitNo().isEmpty() ? walkInNumber(visit, today) : visit.getVisitNo();
        } catch (ValidationException e) { // without a number the reply could not be logged, so the AI is not asked
            return new Counselling(false, AIHelper.getHardcodedChecklist(), "The walk-in visit number could not be saved, so the AI was not asked.");
        }
        StringBuilder summary = new StringBuilder();
        for (int i = 0; i < visit.getGroupCount(); i++) {
            PendingReturn.Group g = visit.getGroup(i);
            summary.append("Reason=").append(g.reason).append(", Cond=").append(g.condition)
                   .append(", Exp=").append(g.expiryStatus(today)).append(", Pens=").append(g.penCount).append("; ");
        }
        summary.append("Needles=").append(visit.getLooseNeedles());

        boolean fromAi = false;
        String[] lines = AIHelper.getHardcodedChecklist();
        String logged;
        try {
            String reply = aiHelper.ask(AIHelper.counsellingPrompt(visit, today));
            try {
                lines = ClinicalValidator.validateAndExtractLines(reply);
                fromAi = true;
                logged = String.join("\n", lines);
            } catch (AIServiceException rejected) {
                logged = "REJECTED: " + rejected.getMessage() + " Checklist shown.\n"
                        + (reply.length() > MAX_LOGGED_REPLY ? reply.substring(0, MAX_LOGGED_REPLY) : reply);
            }
        } catch (AIServiceException failed) {
            logged = "FAILED: " + failed.getMessage() + " Checklist shown."; // AIHelper keeps keys and error bodies out
        }
        String warning = "";
        try {
            fileManager.appendAiLog(java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                    today.toString().replace("-", "") + "-" + no, summary.toString(), logged);
        } catch (IOException e) {
            warning = "The AI audit log could not be saved.";
        }
        return new Counselling(fromAi, lines, warning);
    }

    public String getBranchId() { return branchId; }
    public boolean isDemoData() { return demoData; }
    public boolean isPatientMotion() { return patientMotion; }
    public String getPenBodyStream() { return penBodyStream; }
    Staff[] getStaffList() { return staffList; }
    public synchronized int getStaffCount() { return staffCount; }
    public synchronized CollectionContainer[] getContainers() { return containers; }
    public synchronized int getContainerCount() { return containerCount; }
    public synchronized ReturnRecord[] getReturns() { return returns; }
    public synchronized int getReturnCount() { return returnCount; }
    public synchronized PickupRecord[] getPickups() { return pickups; }
    public synchronized int getPickupCount() { return pickupCount; }
    public synchronized IncidentRecord[] getIncidents() { return incidents; }
    public synchronized int getIncidentCount() { return incidentCount; }
}
