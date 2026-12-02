package penreturn;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Scanner;

/**
 * Presentation layer and controller for terminal user interactions.
 * Contains ALL Scanner reading and System.out printing, coordinating with
 * TuiRenderer for visual formatting and InputReader for robust input handling.
 */
public class ConsoleUI {
    private final PenReturnApp app;
    private final TuiRenderer renderer;
    private final InputReader reader;

    public ConsoleUI() {
        this.app = new PenReturnApp();
        FileManager fm = app.getFileManager();
        String uiMode = fm.getConfig("UI_MODE", "UNICODE");
        boolean useColor = "true".equalsIgnoreCase(fm.getConfig("USE_COLOR", "false"));

        this.renderer = new TuiRenderer(uiMode, useColor);
        this.reader = new InputReader(new Scanner(System.in), renderer);

        // Display any reload warnings accumulated during startup
        String[] warnings = fm.getWarnings();
        if (warnings.length > 0) {
            System.out.println("[SYSTEM STARTUP DIAGNOSTICS]");
            for (int i = 0; i < warnings.length; i++) {
                renderer.printWarning(warnings[i]);
            }
            fm.clearWarnings();
        }
    }

    public void start() {
        boolean running = true;
        while (running) {
            renderer.renderHeader(app.getBranchId(), null, null);
            String[] options = new String[]{
                "1. Staff Portal Login (Pharmacist / Manager / Administrator)",
                "2. Patient Instructions Placard (Multilingual Display)",
                "0. Exit Application"
            };
            renderer.renderMenu("MAIN SELECTION MENU", options, "Please select an option (0-2)");

            int choice = reader.readInt("Choice > ", 0, 2);
            switch (choice) {
                case 1:
                    handleLogin();
                    break;
                case 2:
                    showPatientInstructions();
                    break;
                case 0:
                    renderer.printSuccess("Thank you for utilizing PenReturn. System shut down securely.");
                    running = false;
                    break;
            }
        }
    }

    // =========================================================================
    // AUTHENTICATION WORKFLOW (3 ATTEMPTS)
    // =========================================================================

    private void handleLogin() {
        renderer.renderSectionStep(1, 1, "Staff Security Authentication");
        System.out.println("Authorized Staff IDs: Pharmacist (S101), Manager (M201), Admin (A301)");

        int attempts = 0;
        while (attempts < 3) {
            String staffId = reader.readNonEmpty("Enter Staff ID (or 0 to cancel): ", 16);
            if (staffId.equals("0")) return;

            String pin = reader.readPin("Enter 4-Digit Security PIN: ");
            Staff authenticated;
            try {
                authenticated = app.login(staffId, pin);
            } catch (ValidationException e) {
                attempts++;
                renderer.printError(e.getMessage() + ". Attempts remaining: " + (3 - attempts));
                continue;
            }
            renderer.printSuccess("Authentication successful! Welcome, " + authenticated.getName() + ".");
            authenticated.showMenu(this); // polymorphic dispatch to the role menu
            return;
        }
        renderer.printError("Maximum login attempts exceeded. Returning to main menu.");
    }

    // =========================================================================
    // PHARMACIST PORTAL WORKFLOWS
    // =========================================================================

    public void runPharmacistMenu(Pharmacist pharmacist) {
        boolean active = true;
        while (active) {
            renderer.renderHeader(app.getBranchId(), pharmacist.getName(), pharmacist.getRole());
            String[] options = new String[]{
                "1. Pending Visits / Walk-in Return (Safety Checks & Complete)",
                "2. Dedicated Patient Counselling Module",
                "3. View Storage Container Capacity & Status",
                "4. Mark Container Ready / Sealed for Pickup",
                "5. View Today's Return Transactions",
                "6. Launch Patient Multilingual Placard Display",
                "7. Search Returns / Void a Return",
                "0. Logout to Main Menu"
            };
            renderer.renderMenu("CLINICAL PHARMACIST DASHBOARD", options, "Select option (0-7)");

            int choice = reader.readInt("Choice > ", 0, 7);
            switch (choice) {
                case 1:
                    processNewReturn(pharmacist);
                    break;
                case 2:
                    runDedicatedCounselling(pharmacist);
                    break;
                case 3:
                    renderer.renderContainerDashboard(app.getContainers(), app.getContainerCount());
                    reader.readLine("\nPress Enter to return to menu...");
                    break;
                case 4:
                    sealContainerForPickup(pharmacist);
                    break;
                case 5:
                    viewTodayReturns();
                    break;
                case 6:
                    showPatientInstructions();
                    break;
                case 7:
                    searchReturns(pharmacist);
                    break;
                case 0:
                    renderer.printSuccess("Logged out from Pharmacist Portal.");
                    active = false;
                    break;
            }
        }
    }

    /** Pending visits for today, or a walk-in (spec P1/P2). */
    private void processNewReturn(Pharmacist pharmacist) {
        LocalDate today = LocalDate.now();
        int[] n = new int[1];
        PendingReturn[] rows = app.getFileManager().loadPending(n, today.toString());
        renderer.renderSectionStep(1, 1, "Pending Visits and Walk-in Returns");
        if (rows.length == 0) System.out.println("No pending visits today.");
        for (int i = 0; i < rows.length; i++) System.out.println("  " + visitLine(rows[i]));
        System.out.println("Type a visit number (e.g. V-001), W for a walk-in, or 0 to go back.");
        String in = reader.readNonEmpty("Visit > ", 12).trim();
        if (in.equals("0")) return;
        PendingReturn visit = null;
        if (in.equalsIgnoreCase("W")) {
            visit = new PendingReturn("en", 0);
        } else {
            for (int i = 0; i < rows.length && visit == null; i++) if (rows[i].getVisitNo().equalsIgnoreCase(in)) visit = rows[i];
            if (visit == null) { renderer.printError("No pending visit found."); return; }
        }
        runVisit(pharmacist, visit, today);
    }

    private static String visitLine(PendingReturn p) {
        int pens = 0;
        for (int g = 0; g < p.getGroupCount(); g++) pens += p.getGroup(g).penCount;
        return (p.getVisitNo().isEmpty() ? "Walk-in" : p.getVisitNo()) + " | groups: " + p.getGroupCount() + " | pens: " + pens + " | loose needles: " + p.getLooseNeedles();
    }

    private PendingReturn.Group readGroup() {
        String needle = reader.readChoice("Needle still attached? [YES, NO, UNSURE]: ", PendingReturn.NEEDLE_ANSWERS);
        int pens = reader.readInt("Number of pens in this group (1-20): ", 1, PendingReturn.MAX_PENS);
        String cond = reader.readChoice("Condition [EMPTY, PARTIAL, UNOPENED]: ", PendingReturn.CONDITIONS);
        String exp = "NONE";
        if (!cond.equals("EMPTY")) exp = reader.readNonEmpty("Expiry month YYYY-MM, or UNREADABLE: ", 10).toUpperCase();
        String reason = reader.readChoice("Reason [SIDE_EFFECTS, DOSE_CHANGE, EXPIRED, NO_LONGER_NEEDED, OTHER]: ", PendingReturn.REASONS);
        return new PendingReturn.Group(needle, pens, cond, exp, reason);
    }

    /** Edit loop for one visit; leaves when the visit is completed or cancelled, or the pharmacist goes back. */
    private void runVisit(Pharmacist pharmacist, PendingReturn visit, LocalDate today) {
        boolean walkIn = visit.getVisitNo().isEmpty();
        while (true) {
            renderer.renderSectionStep(1, 3, (walkIn ? "Walk-in return" : "Visit " + visit.getVisitNo()) + ": check the details");
            System.out.println("Loose needles: " + visit.getLooseNeedles() + (visit.isNeedleOnly() ? "  (needles only, no pens)" : ""));
            for (int i = 0; i < visit.getGroupCount(); i++) {
                PendingReturn.Group g = visit.getGroup(i);
                System.out.println("  Group " + (i + 1) + ": " + g.penCount + " pen(s) | needle " + g.needle + " | " + g.condition
                        + " | expiry " + g.expiryMonth + " | " + g.reason);
            }
            System.out.println("\n  1. Continue: safety checks and complete");
            System.out.println("  2. Change loose needles");
            System.out.println("  3. Add a group of pens (max " + PendingReturn.MAX_GROUPS + ")");
            System.out.println("  4. Change a group");
            System.out.println("  5. Remove a group");
            if (!walkIn) System.out.println("  6. Cancel this visit (deletes it)");
            System.out.println("  0. Back (nothing is saved)");
            int c = reader.readInt("Choice > ", 0, walkIn ? 5 : 6);
            try {
                if (c == 0) return;
                else if (c == 1) { if (finishVisit(pharmacist, visit, today)) return; }
                else if (c == 2) visit.setLooseNeedles(reader.readInt("Loose needles (0-100): ", 0, PendingReturn.MAX_NEEDLES));
                else if (c == 3) visit.addGroup(readGroup());
                else if (c >= 4 && c <= 5 && visit.getGroupCount() == 0) renderer.printError("There are no groups.");
                else if (c == 4) {
                    int k = reader.readInt("Group number: ", 1, visit.getGroupCount()) - 1;
                    PendingReturn.Group g = readGroup();
                    visit.removeGroup(k);
                    visit.addGroup(g); // moves to the end; the order only decides which group carries the loose needles
                } else if (c == 5) visit.removeGroup(reader.readInt("Group number: ", 1, visit.getGroupCount()) - 1);
                else if (c == 6) {
                    if (reader.readYesNo("Cancel visit " + visit.getVisitNo() + "? It will be deleted. (Y/N): ")) {
                        app.cancelVisit(pharmacist, visit.getVisitNo(), today);
                        renderer.printSuccess("Visit " + visit.getVisitNo() + " cancelled.");
                        return;
                    }
                }
            } catch (ValidationException e) {
                renderer.printError(e.getMessage());
            }
        }
    }

    /** Safety checks, counselling, preview and the final confirm. True when the visit was completed. */
    private boolean finishVisit(Pharmacist pharmacist, PendingReturn visit, LocalDate today) {
        for (int i = 0; i < visit.getGroupCount(); i++) {
            PendingReturn.Group g = visit.getGroup(i);
            if ("UNSURE".equals(g.needle)) {
                g.needle = reader.readYesNo("Group " + (i + 1) + ": is the needle still attached to the pens? (Y/N): ") ? "YES" : "NO";
            }
        }
        VisitPlan plan;
        try {
            plan = app.previewVisit(pharmacist, visit, today);
        } catch (ValidationException e) {
            renderer.printError(e.getMessage() + (e.getGroup() >= 0 ? " (group " + (e.getGroup() + 1) + ")" : ""));
            return false;
        } catch (ContainerFullException e) {
            renderer.printError(e.getMessage());
            return false;
        }

        // Safety checks (ticked by hand)
        renderer.renderSectionStep(2, 3, "Safety Checks");
        SafetyChecks need = SafetyChecks.required(plan.records);
        SafetyChecks checks = new SafetyChecks();
        boolean attached = false;
        for (int i = 0; i < plan.records.length; i++) if (plan.records[i].needleAttached) attached = true;
        if (attached) {
            renderer.renderPanel("NEEDLE ATTACHED: NEVER REFUSE", new String[]{
                "Accept the pens. The whole pen with its needle goes into the rigid sharps container.",
                "One incident is recorded for each such group."});
        }
        if (need.needlesRemoved) checks.needlesRemoved = reader.readYesNo("Needles removed from the pens? (Y/N): ");
        if (need.needlesInSharps) checks.needlesInSharps = reader.readYesNo("Needles put in the rigid sharps container? (Y/N): ");
        if (need.penBodiesBagged) checks.penBodiesBagged = reader.readYesNo("Pen bodies bagged and dry? (Y/N): ");
        if (need.wholePenInSharps) checks.wholePenInSharps = reader.readYesNo("Whole pens with needles placed in the rigid sharps container? (Y/N): ");
        checks.visualInspection = reader.readYesNo("Visual inspection done by the pharmacist? (Y/N): ");
        String incidentNote = "";
        if (need.wholePenInSharps) {
            incidentNote = reader.readLine("Optional incident note (max 140 characters; do not enter names or personal details): ");
        }

        // Counselling
        renderer.renderSectionStep(3, 3, "Counselling");
        boolean sideEffects = false;
        for (int i = 0; i < visit.getGroupCount(); i++) if ("SIDE_EFFECTS".equals(visit.getGroup(i).reason)) sideEffects = true;
        boolean notice = false;
        if (sideEffects) {
            renderer.renderPanel("MANDATORY CLINICAL PROTOCOL: ADVERSE REACTION", new String[]{
                "Refer the patient to their prescribing clinician.",
                "Do NOT recommend dosage adjustment, skipping or stopping."});
            notice = reader.readYesNo("Referral notice read and acknowledged? (Y/N): ");
        }
        boolean counselled = reader.readYesNo("Counselled the patient? (Y/N): ");
        boolean aiUsed = false;
        if (counselled && visit.getGroupCount() > 0 && reader.readYesNo("Get 3 suggested questions from the AI assistant? (Y/N): ")) {
            PendingReturn.Group g = visit.getGroup(0);
            String status = g.expiryStatus(today);
            try {
                String[] questions = app.counsellingQuestions(pharmacist, g.reason, g.condition, status, "");
                aiUsed = true;
                renderer.renderPanel("AI SUGGESTED QUESTIONS", questions);
                try {
                    app.getFileManager().appendAiLog(LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME), app.generateSlipId(),
                            "Reason=" + g.reason + ", Cond=" + g.condition + ", Exp=" + status, questions[0] + "\n" + questions[1] + "\n" + questions[2]);
                } catch (IOException ioe) {
                    renderer.printWarning("The AI audit log could not be saved: " + ioe.getMessage());
                }
            } catch (AIServiceException | ValidationException ase) {
                renderer.printWarning("AI Service Notice: " + ase.getMessage());
                renderer.renderPanel("STANDARD 5-STEP CLINICAL COUNSELLING CHECKLIST", AIHelper.getHardcodedChecklist());
            }
        } else if (counselled) {
            renderer.renderPanel("STANDARD 5-STEP CLINICAL COUNSELLING CHECKLIST", AIHelper.getHardcodedChecklist());
        }

        // Bin cards and confirm. Nothing is sealed or saved before this final yes.
        String[] lines = new String[plan.records.length + plan.replacements.length + 1];
        int k = 0;
        for (int i = 0; i < plan.records.length; i++) {
            BuiltRecord b = plan.records[i];
            lines[k++] = "Record " + (i + 1) + ": " + b.action + " | sharps " + b.sharpsItems() + " -> " + (plan.sharpsIds[i] != null ? plan.sharpsIds[i] : "N/A")
                    + " | pen bodies " + b.penBodyItems() + " -> " + (plan.penBodyIds[i] != null ? plan.penBodyIds[i] : "N/A") + " | wastage " + b.wastage;
        }
        for (int i = 0; i < plan.replacements.length; i++) {
            VisitPlan.Replacement r = plan.replacements[i];
            lines[k++] = "Container " + (r.oldId != null ? r.oldId : "(none)") + " can't fit these items. Replace it with " + r.newId + ", then confirm.";
        }
        lines[k++] = "Counselled: " + (counselled ? "YES" : "NO") + " | AI used: " + (aiUsed ? "YES" : "NO");
        renderer.renderPanel("VISIT PREVIEW (nothing saved yet)", java.util.Arrays.copyOf(lines, k));
        if (!plan.needsReplacement() && !reader.readYesNo("Complete this visit? (Y/N): ")) {
            renderer.printWarning("Not completed. Nothing was saved.");
            return false;
        }
        try {
            VisitResult res = app.completeVisit(visit, pharmacist, today, checks, notice, counselled, aiUsed, incidentNote,
                    p -> reader.readYesNo("Replace the container(s) listed above and complete the visit? (Y/N): "));
            renderer.printSuccess("Visit completed" + (res.visitNo != null ? " (" + res.visitNo + ")" : "") + ".");
            for (int i = 0; i < res.records.length; i++) {
                ReturnRecord r = res.records[i];
                System.out.println("  " + r.getSlipId() + " | sharps " + r.getSharpsContainerId() + " | pen bodies " + r.getPenBodyContainerId() + " | " + r.getWastageCategory());
            }
            reader.readLine("\nPress Enter to return to menu...");
            return true;
        } catch (SafetyGateException e) {
            renderer.printError("Safety check: " + e.getMessage());
        } catch (ValidationException | ContainerFullException e) {
            renderer.printError(e.getMessage());
        } catch (IOException e) {
            renderer.printError("Could not save: " + e.getMessage());
        }
        return false;
    }

    private void runDedicatedCounselling(Staff staff) {
        renderer.renderSectionStep(1, 1, "Standalone Patient Counselling Consultation");
        System.out.println("Select Patient Return Reason Context:");
        System.out.println("  1. SIDE_EFFECTS");
        System.out.println("  2. DOSE_CHANGE");
        System.out.println("  3. EXPIRED");
        System.out.println("  4. NO_LONGER_NEEDED");
        System.out.println("  5. OTHER");
        int r = reader.readInt("Reason (1-5): ", 1, 5);
        String reason = r == 1 ? "SIDE_EFFECTS" : (r == 2 ? "DOSE_CHANGE" : (r == 3 ? "EXPIRED" : (r == 4 ? "NO_LONGER_NEEDED" : "OTHER")));

        String cond = reader.readChoice("Select Condition [EMPTY, PARTIAL, UNOPENED]: ", new String[]{"EMPTY", "PARTIAL", "UNOPENED"});
        String exp = reader.readChoice("Select Expiry [UNEXPIRED, EXPIRED, UNKNOWN]: ", new String[]{"UNEXPIRED", "EXPIRED", "UNKNOWN"});
        String note = reader.readOptional("Clinical note (optional): ", 100);

        if ("SIDE_EFFECTS".equalsIgnoreCase(reason)) {
            renderer.renderPanel("MANDATORY CLINICAL PROTOCOL: ADVERSE REACTION", new String[]{
                "CRITICAL: Refer patient immediately to their prescribing clinician.",
                "Do NOT advise dosage changes, stopping medication, or unit modifications."
            });
        }

        try {
            System.out.println("Querying ILMU AI Advisory Service...");
            String[] questions = app.counsellingQuestions(staff, reason, cond, exp, note);
            renderer.renderPanel("ADVISORY CLINICAL QUESTIONS", questions);
        } catch (AIServiceException | ValidationException e) {
            renderer.printWarning("AI Service Unavailable: " + e.getMessage());
            renderer.renderPanel("STANDARD 5-STEP CLINICAL CHECKLIST", AIHelper.getHardcodedChecklist());
        }
        reader.readLine("\nPress Enter to return to menu...");
    }

    private void sealContainerForPickup(Staff staff) {
        renderer.renderSectionStep(1, 1, "Seal Container for Contractor Pickup");
        renderer.renderContainerDashboard(app.getContainers(), app.getContainerCount());

        String id = reader.readNonEmpty("Enter Container ID to SEAL (e.g. SC-B101-01, or 0 to back): ", 20);
        if (id.equals("0")) return;

        CollectionContainer c = app.findContainer(id);
        if (c == null) {
            renderer.printError("Container " + id + " not found.");
            return;
        }
        if (!"ACTIVE".equalsIgnoreCase(c.getStatus())) {
            renderer.printError("Container " + id + " is already " + c.getStatus() + ".");
            return;
        }

        boolean confirm = reader.readYesNo("Confirm sealing container " + id + " (Current fill: " + c.getCurrentCount() + "/" + c.getCapacity() + ")? (Y/N): ");
        if (confirm) {
            String today = LocalDate.now().toString();
            try {
                CollectionContainer fresh = app.sealContainer(staff, id, today);
                renderer.printSuccess("Container " + id + " successfully SEALED on " + today + ". Ready for courier pickup. New active container: " + fresh.getContainerId());
            } catch (ValidationException | ContainerFullException | IOException e) {
                renderer.printError("The container was not sealed: " + e.getMessage());
            }
        }
        reader.readLine("\nPress Enter to continue...");
    }

    private void viewTodayReturns() {
        renderer.renderSectionStep(1, 1, "Today's Return Transactions");
        String today = LocalDate.now().toString();
        int count = 0;

        System.out.printf("  %-15s | %-12s | %-15s | %-7s | %-7s | %-8s\n",
                "Slip ID", "Reason", "Wastage Class", "Pens", "Needles", "Attached");
        System.out.println("  " + "─".repeat(74));

        ReturnRecord[] returns = app.getReturns();
        for (int i = 0; i < app.getReturnCount(); i++) {
            ReturnRecord r = returns[i];
            if (r != null && today.equals(r.getDate())) {
                count++;
                System.out.printf("  %-15s | %-12s | %-15s | %7d | %7d | %-8s\n",
                        r.getSlipId(), r.getReason(), r.getWastageCategory(),
                        r.getPenBodyCount(), r.getNeedleCount(), (r.isNeedleAttached() ? "YES" : "NO"));
            }
        }
        if (count == 0) {
            System.out.println("  (No return transactions logged today yet)");
        }
        reader.readLine("\nPress Enter to continue...");
    }

    /** Search with paging and detail (pharmacist and manager); only a pharmacist can void from the detail. */
    private void searchReturns(Staff staff) {
        renderer.renderSectionStep(1, 1, "Search Returns");
        String slip = reader.readOptional("Slip ID or number (Enter to skip): ", 20);
        String from = reader.readOptional("Date, or from-date, yyyy-MM-dd (Enter to skip): ", 10);
        String to = from.isEmpty() ? "" : reader.readOptional("To-date (Enter for a single day): ", 10);
        String reason = reader.readOptional("Reason " + String.join("/", PendingReturn.REASONS) + " (Enter to skip): ", 20);
        int page = 0;
        while (true) {
            try {
                SearchPage sp = app.searchReturns(staff, slip, from, to, reason, page);
                if (sp.total == 0) { System.out.println("  " + sp.message); break; }
                page = sp.page;
                for (int i = 0; i < sp.rows.length; i++) System.out.println("  " + (i + 1) + ". " + SearchPage.rowText(sp.rows[i]));
                System.out.println("  Page " + (page + 1) + " of " + sp.pageCount + " (" + sp.total + " found)");
                String cmd = reader.readOptional("Row number for detail, N next, P previous, Enter to stop: ", 10).trim().toUpperCase();
                if (cmd.isEmpty()) break;
                if (cmd.equals("N")) { page++; continue; }
                if (cmd.equals("P")) { page = Math.max(0, page - 1); continue; }
                int row;
                try { row = Integer.parseInt(cmd); } catch (NumberFormatException e) { renderer.printError("Enter a row number, N, P or nothing."); continue; }
                if (row < 1 || row > sp.rows.length) { renderer.printError("No such row."); continue; }
                showReturnDetail(sp.rows[row - 1].getSlipId(), staff);
            } catch (ValidationException e) {
                renderer.printError(e.getMessage());
                break;
            }
        }
        reader.readLine("\nPress Enter to continue...");
    }

    private void showReturnDetail(String slipId, Staff staff) throws ValidationException {
        ReturnDetail d = app.returnDetail(staff, slipId);
        renderer.renderPanel("RETURN " + slipId, d.fieldLines());
        System.out.println("  Incidents: " + d.incidents.length);
        for (int i = 0; i < d.incidents.length; i++) {
            IncidentRecord n = d.incidents[i];
            System.out.println("    " + n.getIncidentId() + " | " + n.getDate() + " | " + n.getType() + " | " + n.getStaffId() + " | " + n.getNote());
        }
        if (!(staff instanceof Pharmacist) || d.record.isVoided()) return;
        if (!reader.readYesNo("Void this return? (Y/N): ")) return;
        String cause = reader.readNonEmpty("Cause of the void (max 140 characters): ", 140);
        if (!reader.readYesNo("Confirm void of " + slipId + "; its items leave the bins (Y/N): ")) return;
        try {
            app.voidReturn(slipId, staff, cause, LocalDate.now());
            renderer.printSuccess(slipId + " is voided.");
        } catch (ValidationException | IOException e) {
            renderer.printError("Not voided: " + e.getMessage());
        }
    }

    // =========================================================================
    // PHARMACY MANAGER WORKFLOWS
    // =========================================================================

    public void runManagerMenu(PharmacyManager manager) {
        boolean active = true;
        while (active) {
            renderer.renderHeader(app.getBranchId(), manager.getName(), manager.getRole());
            String[] options = new String[]{
                "1. Manage Containers (View Dashboard / Seal)",
                "2. Record Contractor Pickup & Generate Manifest",
                "3. Monthly Report",
                "4. Export Month for Consolidation",
                "5. Consolidation Report (imported branch files)",
                "6. Search Returns",
                "7. Pickup History",
                "0. Logout to Main Menu"
            };
            renderer.renderMenu("PHARMACY MANAGER LOGISTICS PORTAL", options, "Select option (0-7)");

            int choice = reader.readInt("Choice > ", 0, 7);
            switch (choice) {
                case 1:
                    manageContainersManager(manager);
                    break;
                case 2:
                    recordContractorPickup(manager);
                    break;
                case 3:
                    exportMonthlyReport(manager);
                    break;
                case 4:
                    exportBranchConsolidation(manager);
                    break;
                case 5:
                    consolidationReport(manager);
                    break;
                case 6:
                    searchReturns(manager);
                    break;
                case 7:
                    showPickupHistory(manager);
                    break;
                case 0:
                    renderer.printSuccess("Logged out from Manager Portal.");
                    active = false;
                    break;
            }
        }
    }

    private void manageContainersManager(Staff staff) {
        renderer.renderContainerDashboard(app.getContainers(), app.getContainerCount());
        String warn = app.fillWarning();
        if (!warn.isEmpty()) renderer.printWarning(warn);
        System.out.println("\nOptions: [1] Seal Active Container  [0] Back");
        if (reader.readInt("Choice > ", 0, 1) == 1) sealContainerForPickup(staff);
    }

    private void recordContractorPickup(PharmacyManager manager) {
        renderer.renderSectionStep(1, 1, "Contractor Waste Pickup & Manifest Dispatch");
        CollectionContainer[] sealed = app.sealedContainers();
        if (sealed.length == 0) {
            renderer.printWarning("There are no SEALED containers to pick up.");
            reader.readLine("Press Enter to continue...");
            return;
        }
        for (int i = 0; i < sealed.length; i++) System.out.println("  " + (i + 1) + ". " + sealed[i]);
        String picked = reader.readNonEmpty("Numbers of the containers, one type only, separated by commas (0 to back): ", 600);
        if (picked.equals("0")) return;
        String[] parts = picked.split(",");
        String[] ids = new String[parts.length];
        for (int i = 0; i < parts.length; i++) {
            int n = listNumber(parts[i], sealed.length);
            if (n == 0) {
                renderer.printError("No container number \"" + parts[i].trim() + "\" in the list.");
                reader.readLine("Press Enter to continue...");
                return;
            }
            ids[i] = sealed[n - 1].getContainerId();
        }
        String date = reader.readLine("Pickup date yyyy-MM-dd (Enter for today): ");
        String[] names = app.contractorNames();
        for (int i = 0; i < names.length; i++) System.out.println("  " + (i + 1) + ". " + names[i]);
        String contractor = reader.readLine(names.length == 0 ? "Contractor name: " : "Contractor (number of an earlier name, or type a name): ");
        int earlier = listNumber(contractor, names.length);
        if (earlier > 0) contractor = names[earlier - 1];

        System.out.println("  Containers: " + String.join(", ", ids));
        System.out.println("  Date: " + (date.isEmpty() ? LocalDate.now().toString() : date) + "   Contractor: " + contractor);
        if (!reader.readYesNo("Record this pickup? It cannot be undone. (Y/N): ")) return;
        try {
            ManifestReport manifest = app.recordPickup(ids, date, contractor, manager, LocalDate.now());
            renderer.printSuccess("Pickup recorded. Manifest " + manifest.getManifestId() + " saved in the reports folder.");
            System.out.println("\n" + manifest.generate());
        } catch (ValidationException | IOException | RuntimeException e) {
            renderer.printError("Pickup not recorded: " + e.getMessage());
        }
        reader.readLine("Press Enter to continue...");
    }

    /** The 1-based list number typed, or 0 when the text is not a number from 1 to max. */
    private static int listNumber(String text, int max) {
        try {
            int n = Integer.parseInt(text.trim());
            return n >= 1 && n <= max ? n : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void showPickupHistory(Staff manager) {
        renderer.renderSectionStep(1, 1, "Pickup History");
        PickupRecord[][] history;
        try { history = app.pickupHistory(manager); }
        catch (ValidationException e) { renderer.printError(e.getMessage()); return; }
        if (history.length == 0) System.out.println("  (No pickups recorded yet)");
        for (int i = 0; i < history.length; i++) System.out.println("  " + (i + 1) + ". " + ManifestReport.summary(history[i]));
        if (history.length > 0) {
            int n = reader.readInt("Number to view its manifest (0 to back) > ", 0, history.length);
            if (n == 0) return;
            try {
                System.out.println("\n" + app.manifestText(manager, history[n - 1][0].getManifestId()));
            } catch (ValidationException | IOException e) {
                renderer.printError("Could not open the manifest: " + e.getMessage());
            }
        }
        reader.readLine("\nPress Enter to continue...");
    }

    private String readMonth() {
        return reader.readLine("Month YYYY-MM (Enter for the current month): ");
    }

    private void exportMonthlyReport(Staff staff) {
        renderer.renderSectionStep(1, 1, "Monthly Report");
        try {
            MonthlyReport rep = app.monthlyReport(staff, readMonth(), LocalDate.now());
            String text = rep.generate();
            System.out.println("\n" + text);
            saveReportFile(rep.getFileName(), text);
        } catch (ValidationException | RuntimeException e) {
            renderer.printError("No report: " + e.getMessage());
        }
        reader.readLine("Press Enter to continue...");
    }

    private void exportBranchConsolidation(Staff staff) {
        renderer.renderSectionStep(1, 1, "Export Month for Consolidation");
        try {
            LocalDate today = LocalDate.now();
            String month = PenReturnApp.reportMonth(readMonth(), today);
            System.out.println("\n" + app.exportText(staff, month, today));
            try {
                renderer.printSuccess("Exported to " + app.exportMonth(staff, month, today, false));
            } catch (ValidationException e) {
                if (!"exists".equals(e.getCode())) throw e;
                if (reader.readYesNo(e.getMessage() + " Overwrite it? (Y/N): "))
                    renderer.printSuccess("Exported to " + app.exportMonth(staff, month, today, true));
                else renderer.printWarning("Not saved; the old file was kept.");
            }
        } catch (ValidationException | IOException | RuntimeException e) {
            renderer.printError("Export failed: " + e.getMessage());
        }
        reader.readLine("Press Enter to continue...");
    }

    private void consolidationReport(Staff staff) {
        renderer.renderSectionStep(1, 1, "Consolidation Report (local data is not changed)");
        try {
            LocalDate today = LocalDate.now();
            String month = PenReturnApp.reportMonth(readMonth(), today);
            String[] names = app.getFileManager().importFileNames();
            System.out.println("  Import folder: " + app.getFileManager().getImportsDir());
            if (names.length == 0) System.out.println("  (No files there; the report will cover this branch only)");
            for (int i = 0; i < names.length; i++) System.out.println("  " + (i + 1) + ". " + names[i]);
            String[] chosen = new String[0];
            if (names.length > 0) {
                String picked = reader.readLine("Numbers of up to 5 files, separated by commas (Enter for none): ");
                if (!picked.isEmpty()) {
                    String[] parts = picked.split(",");
                    chosen = new String[parts.length];
                    for (int i = 0; i < parts.length; i++) {
                        int n = listNumber(parts[i], names.length);
                        if (n == 0) throw new ValidationException("No file number \"" + parts[i].trim() + "\" in the list.");
                        chosen[i] = names[n - 1];
                    }
                }
            }
            ConsolidatedReport rep = app.consolidationReport(staff, month, chosen, today);
            String text = rep.generate();
            System.out.println("\n" + text);
            saveReportFile(rep.getFileName(), text);
        } catch (ValidationException | RuntimeException e) {
            renderer.printError("No report: " + e.getMessage());
        }
        reader.readLine("Press Enter to continue...");
    }

    /** Saves into the reports folder, asking before an existing file is replaced. */
    private void saveReportFile(String fileName, String text) {
        FileManager fm = app.getFileManager();
        try {
            try {
                renderer.printSuccess("Saved to " + fm.saveReport(fileName, text, false));
            } catch (ValidationException e) {
                if (!"exists".equals(e.getCode())) throw e;
                if (reader.readYesNo(e.getMessage() + " Overwrite it? (Y/N): "))
                    renderer.printSuccess("Saved to " + fm.saveReport(fileName, text, true));
                else renderer.printWarning("Not saved; the old file was kept.");
            }
        } catch (ValidationException | IOException e) {
            renderer.printError("The report was not saved: " + e.getMessage());
        }
    }

    // =========================================================================
    // ADMINISTRATOR WORKFLOWS
    // =========================================================================

    public void runAdminMenu(Administrator admin) {
        boolean active = true;
        while (active) {
            renderer.renderHeader(app.getBranchId(), admin.getName(), admin.getRole());
            String[] options = new String[]{
                "1. System Operational Statistics & KPI Overview",
                "2. View AI Advisory Audit Log (Paged Viewer)",
                "3. View Data File Integrity & Record Counts",
                "4. View Active System Configuration Parameters",
                "5. Staff Management (add / deactivate / reactivate / reset PIN)",
                "0. Logout to Main Menu"
            };
            renderer.renderMenu("SYSTEM ADMINISTRATOR AUDIT PORTAL", options, "Select option (0-5)");

            int choice = reader.readInt("Choice > ", 0, 5);
            switch (choice) {
                case 1:
                    viewSystemStatistics();
                    break;
                case 2:
                    viewPagedAiLogs();
                    break;
                case 3:
                    viewDataFileIntegrity();
                    break;
                case 4:
                    viewSystemConfig();
                    break;
                case 5:
                    staffManagement(admin);
                    break;
                case 0:
                    renderer.printSuccess("Logged out from Administrator Portal.");
                    active = false;
                    break;
            }
        }
    }

    private void staffManagement(Staff admin) {
        while (true) {
            renderer.renderSectionStep(1, 1, "Staff Management (PINs are never shown)");
            try {
                String[][] rows = app.staffRows(admin);
                for (int i = 0; i < rows.length; i++) System.out.printf("  %-6s %-30s %-11s %s%n", rows[i][0], rows[i][1], rows[i][2], rows[i][3]);
                System.out.println("\n  1. Add account   2. Deactivate   3. Reactivate   4. Reset PIN   0. Back");
                int c = reader.readInt("Choice > ", 0, 4);
                if (c == 0) return;
                if (c == 1) {
                    String name = reader.readNonEmpty("Name (2-40 characters): ", 40);
                    String role = reader.readChoice("Role (PHARMACIST/MANAGER/ADMIN): ", new String[]{"PHARMACIST", "MANAGER", "ADMIN"});
                    String p1 = reader.readPin("New 4-digit PIN: ");
                    String p2 = reader.readPin("Enter the PIN again: ");
                    Staff s = app.addStaff(admin, name, role, p1, p2);
                    renderer.printSuccess("Added " + s.getStaffId() + " (" + s.getName() + ").");
                } else {
                    String id = reader.readNonEmpty("Staff ID: ", 16);
                    if (c == 2 || c == 3) {
                        app.setStaffActive(admin, id, c == 3);
                        renderer.printSuccess(id + (c == 3 ? " reactivated." : " deactivated."));
                    } else {
                        String p1 = reader.readPin("New 4-digit PIN: ");
                        String p2 = reader.readPin("Enter the PIN again: ");
                        app.resetPin(admin, id, p1, p2);
                        renderer.printSuccess("PIN reset for " + id + ".");
                    }
                }
            } catch (ValidationException | IOException | RuntimeException e) {
                renderer.printError(e.getMessage());
            }
        }
    }

    private void viewSystemStatistics() {
        renderer.renderSectionStep(1, 1, "System Operational KPI Summary");
        int totalReturns = app.getReturnCount();
        int totalPens = 0;
        int totalNeedles = 0;
        int breaches = 0;
        int counselled = 0;

        ReturnRecord[] arr = app.getReturns();
        for (int i = 0; i < totalReturns; i++) {
            if (arr[i] != null && !arr[i].isVoided()) {
                totalPens += arr[i].getPenBodyCount();
                totalNeedles += arr[i].getNeedleCount();
                if (arr[i].isNeedleAttached()) breaches++;
                if (arr[i].isCounselled()) counselled++;
            }
        }

        String[] stats = new String[]{
            "Total Lifetime Return Slips:         " + totalReturns,
            "Total Pen Device Units Diverted:     " + totalPens,
            "Total Sharps & Needles Secured:      " + totalNeedles,
            "Needle-Attached Safety Breaches:     " + breaches + " (100% Never-Refuse Protocol)",
            "Clinical Counselling Sessions:       " + counselled,
            "Active Storage Containers:           " + app.getContainerCount(),
            "Contractor Pickup Manifests:         " + app.manifestCount(),
            "Incident Reports Logged:             " + IncidentRecord.countCounted(app.getIncidents(), app.getIncidentCount(), app.getReturns(), app.getReturnCount())
        };
        renderer.renderPanel("PENRETURN PLATFORM KPIS", stats);
        reader.readLine("\nPress Enter to continue...");
    }

    private void viewPagedAiLogs() {
        renderer.renderSectionStep(1, 1, "AI Advisory Audit Log Viewer (Paged)");
        int[] outCount = new int[1];
        FileManager.AiLogEntry[] logs = app.getFileManager().loadAiLogs(outCount);
        int total = outCount[0];

        if (total == 0) {
            System.out.println("  (AI log is empty: no interactions logged yet)");
            reader.readLine("\nPress Enter to continue...");
            return;
        }

        int pageSize = 5;
        int totalPages = (total + pageSize - 1) / pageSize;
        int currentPage = 1;

        while (true) {
            int start = (currentPage - 1) * pageSize;
            int end = Math.min(start + pageSize, total);

            System.out.printf("\n=== AI INTERACTION AUDIT LOG (Page %d of %d | Total Entries: %d) ===\n",
                    currentPage, totalPages, total);

            for (int i = start; i < end; i++) {
                FileManager.AiLogEntry e = logs[i];
                System.out.println("─".repeat(78));
                System.out.printf("Entry #%d | Time: %s | Slip ID: %s\n", (i + 1), e.timestamp, e.slipId);
                System.out.println("Summary Context: " + e.summary);
                System.out.println("Decoded AI Response:");
                System.out.println("  " + e.reply.replace("\n", "\n  "));
            }
            System.out.println("─".repeat(78));

            System.out.println("Controls: [N]ext Page  [P]revious Page  [0] Return to Menu");
            String cmd = reader.readLine("Command > ").toUpperCase();
            if (cmd.equals("N") && currentPage < totalPages) {
                currentPage++;
            } else if (cmd.equals("P") && currentPage > 1) {
                currentPage--;
            } else if (cmd.equals("0")) {
                break;
            }
        }
    }

    private void viewDataFileIntegrity() {
        renderer.renderSectionStep(1, 1, "Persistent Data File Integrity Verification");
        String[] integrity = app.getFileManager().getDataFileIntegritySummary();
        renderer.renderPanel("DATA DIRECTORY LEDGER STATUS", integrity);
        reader.readLine("\nPress Enter to continue...");
    }

    private void viewSystemConfig() {
        renderer.renderSectionStep(1, 1, "Active System Configuration");
        String[] keys = app.getFileManager().getConfigKeys();
        String[] vals = app.getFileManager().getConfigValues();
        String[] lines = new String[keys.length];

        for (int i = 0; i < keys.length; i++) {
            String val = vals[i];
            if (keys[i].toUpperCase().contains("KEY") && val.length() > 4) {
                val = val.substring(0, 4) + "********";
            }
            lines[i] = String.format("%-18s = %s", keys[i], val);
        }
        renderer.renderPanel("CONFIGURATION PARAMETERS (config.txt)", lines);
        reader.readLine("\nPress Enter to continue...");
    }

    // =========================================================================
    // MULTILINGUAL PATIENT PLACARD (READ-ONLY DISPLAY)
    // =========================================================================

    public void showPatientInstructions() {
        renderer.renderSectionStep(1, 1, "Patient Instructional Display Placard");
        System.out.println("Select Patient Language / Pilih Bahasa / 选择语言 / மொழியைத் தேர்ந்தெடுக்கவும்:");
        System.out.println("  1. English (EN)");
        System.out.println("  2. Bahasa Melayu (BM)");
        System.out.println("  3. Chinese (ZH)");
        System.out.println("  4. Tamil (TA)");
        System.out.println("  0. Return");

        int choice = reader.readInt("Choice > ", 0, 4);
        if (choice == 0) return;

        String lang = "en";
        switch (choice) {
            case 1: lang = "en"; break;
            case 2: lang = "bm"; break;
            case 3: lang = "zh"; break;
            case 4: lang = "ta"; break;
        }

        String content = app.getFileManager().readInstructionFile(lang);
        System.out.println("\n" + content);
        reader.readLine("\nPress [Enter] to exit patient display placard...");
    }
}
