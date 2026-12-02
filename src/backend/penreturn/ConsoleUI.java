package penreturn;

import java.io.File;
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
            Staff authenticated = app.authenticate(staffId, pin);

            if (authenticated != null) {
                renderer.printSuccess("Authentication successful! Welcome, " + authenticated.getName() + ".");
                // Polymorphic dispatch to role menu
                authenticated.showMenu(this);
                return;
            } else {
                attempts++;
                int remaining = 3 - attempts;
                renderer.printError("Invalid Staff ID or Security PIN. Attempts remaining: " + remaining);
            }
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
                "1. Process New Pen Return (4-Step TUI Flow & Safety Gate)",
                "2. Dedicated Patient Counselling Module",
                "3. View Storage Container Capacity & Status",
                "4. Mark Container Ready / Sealed for Pickup",
                "5. View Today's Return Transactions",
                "6. Launch Patient Multilingual Placard Display",
                "0. Logout to Main Menu"
            };
            renderer.renderMenu("CLINICAL PHARMACIST DASHBOARD", options, "Select option (0-6)");

            int choice = reader.readInt("Choice > ", 0, 6);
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
                    sealContainerForPickup();
                    break;
                case 5:
                    viewTodayReturns();
                    break;
                case 6:
                    showPatientInstructions();
                    break;
                case 0:
                    renderer.printSuccess("Logged out from Pharmacist Portal.");
                    active = false;
                    break;
            }
        }
    }

    private void processNewReturn(Pharmacist pharmacist) {
        renderer.renderSectionStep(1, 4, "Return Device & Expiry Details");

        int penCount = reader.readInt("Enter number of pen devices being returned (1-50): ", 1, 50);

        System.out.println("\nSelect Return Reason:");
        System.out.println("  1. SIDE_EFFECTS     - Adverse reactions / intolerance");
        System.out.println("  2. DOSE_CHANGE      - Regimen or dosage adjustment by prescriber");
        System.out.println("  3. EXPIRED          - Product reached expiration date");
        System.out.println("  4. NO_LONGER_NEEDED - Condition resolved / therapy ended");
        System.out.println("  5. OTHER            - Other non-standard circumstances");
        int reasonChoice = reader.readInt("Select Reason (1-5): ", 1, 5);
        String reason = "OTHER";
        switch (reasonChoice) {
            case 1: reason = "SIDE_EFFECTS"; break;
            case 2: reason = "DOSE_CHANGE"; break;
            case 3: reason = "EXPIRED"; break;
            case 4: reason = "NO_LONGER_NEEDED"; break;
            case 5: reason = "OTHER"; break;
        }

        System.out.println("\nSelect Device Condition:");
        System.out.println("  1. EMPTY    - Fully discharged medicine reservoir");
        System.out.println("  2. PARTIAL  - Reservoir contains residual insulin");
        System.out.println("  3. UNOPENED - Device intact in packaging/cap unopened");
        int condChoice = reader.readInt("Select Condition (1-3): ", 1, 3);
        String condition = condChoice == 1 ? "EMPTY" : (condChoice == 2 ? "PARTIAL" : "UNOPENED");

        System.out.println("\nSelect Expiry Status:");
        System.out.println("  1. UNEXPIRED - Printed expiry date is in the future");
        System.out.println("  2. EXPIRED   - Past printed expiry date");
        System.out.println("  3. UNKNOWN   - Label missing, illegible, or unstated");
        int expChoice = reader.readInt("Select Expiry (1-3): ", 1, 3);
        String expiry = expChoice == 1 ? "UNEXPIRED" : (expChoice == 2 ? "EXPIRED" : "UNKNOWN");

        String derivedWastage = ReturnRecord.computeWastageCategory(condition, expiry);
        System.out.println("-> Derived Clinical Wastage Classification: " + renderer.color(derivedWastage, "\u001B[33m"));

        String rawNote = reader.readOptional("Enter optional clinical observation note (or Enter to skip): ", 120);
        String maskedNote = ClinicalValidator.maskSensitiveNumbers(rawNote);

        // ---------------------------------------------------------------------
        // STEP 2: NEEDLE-SAFETY GATE
        // ---------------------------------------------------------------------
        renderer.renderSectionStep(2, 4, "Clinical Needle-Safety Verification Gate");
        System.out.println("Mandatory clinical checklist before handling:");
        System.out.println("  [1] Are needles removed from pen devices?");
        System.out.println("  [2] Are detached needles deposited into rigid sharps container?");
        System.out.println("  [3] Are pen casings clean, dry, and bagged?");
        System.out.println("  [4] Visual inspection completed by attending pharmacist.");

        boolean needleRemoved = reader.readYesNo("\nConfirm needles have been safely removed from all pens? (Y/N): ");
        boolean needleAttached = !needleRemoved;
        int needleCount = 0;
        String incidentNote = "";

        SharpsContainer targetSharps = null;
        PenBodyContainer targetPenBody = null;

        if (needleAttached) {
            renderer.renderPanel("CRITICAL SAFETY ALERT: ATTACHED NEEDLE DETECTED", new String[]{
                "POLICY: UMMC/UM WIX1002 'NEVER REFUSE' CLINICAL DISPOSAL MANDATE",
                "Patient must NEVER be turned away with an unshielded needle.",
                "Action: Route the entire assembly (pen body + needle) to rigid Sharps container.",
                "All " + penCount + " unit(s) will be counted as biohazard sharps items."
            });

            try {
                targetSharps = app.getActiveSharpsContainer(penCount);
            } catch (ContainerFullException cfe) {
                targetSharps = handleSharpsContainerFull(penCount);
                if (targetSharps == null) {
                    renderer.printError("Intake cancelled: Sharps container unavailable.");
                    return;
                }
            }

            needleCount = penCount;
            System.out.println("Mandatory incident documentation:");
            incidentNote = reader.readNonEmpty("Enter incident observation note (NRIC will be masked): ", 140);
            incidentNote = ClinicalValidator.maskSensitiveNumbers(incidentNote);

        } else {
            needleCount = reader.readInt("Enter number of detached needles deposited into sharps container: ", 0, 100);

            if (needleCount > 0) {
                try {
                    targetSharps = app.getActiveSharpsContainer(needleCount);
                } catch (ContainerFullException cfe) {
                    targetSharps = handleSharpsContainerFull(needleCount);
                    if (targetSharps == null) {
                        renderer.printError("Intake cancelled: Sharps container unavailable.");
                        return;
                    }
                }
            }

            if (penCount > 0) {
                try {
                    targetPenBody = app.getActivePenBodyContainer(penCount);
                } catch (ContainerFullException cfe) {
                    targetPenBody = handlePenBodyContainerFull(penCount);
                    if (targetPenBody == null) {
                        renderer.printError("Intake cancelled: Pen-body container unavailable.");
                        return;
                    }
                }
            }
        }

        // ---------------------------------------------------------------------
        // STEP 3: CLINICAL COUNSELLING & AI ADVISORY
        // ---------------------------------------------------------------------
        renderer.renderSectionStep(3, 4, "Patient Adherence Counselling Module");
        boolean counselled = false;
        boolean aiUsed = false;

        boolean wantCounselling = reader.readYesNo("Conduct clinical counselling consultation with patient? (Y/N): ");
        if (wantCounselling) {
            counselled = true;

            // Non-overridable Prescriber Referral Notice for SIDE_EFFECTS
            if ("SIDE_EFFECTS".equalsIgnoreCase(reason)) {
                renderer.renderPanel("MANDATORY CLINICAL PROTOCOL: ADVERSE REACTION", new String[]{
                    "CRITICAL NOTICE: Refer patient immediately to their prescribing clinician.",
                    "Pharmacist mandate: DO NOT recommend dosage adjustment, change units, or stop.",
                    "Ensure patient has physician contact details for therapeutic review."
                });
            }

            boolean askAi = reader.readYesNo("Query AI Assistant for 3 targeted adherence counselling questions? (Y/N): ");
            String slipIdPreview = app.generateSlipId();

            if (askAi) {
                System.out.println("Connecting to ILMU AI Advisory Service (5s connect / 8s read timeout)...");
                try {
                    String[] questions = app.getAiHelper().generateCounsellingQuestions(reason, condition, expiry, maskedNote);
                    aiUsed = true;
                    renderer.renderPanel("ILMU AI ADVISORY - 3 CLINICAL COUNSELLING QUESTIONS", questions);

                    // Append to audit log
                    String summary = "Reason=" + reason + ", Cond=" + condition + ", Exp=" + expiry + ", Note=" + maskedNote;
                    String formattedReply = questions[0] + "\n" + questions[1] + "\n" + questions[2];
                    try {
                        app.getFileManager().appendAiLog(LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                                slipIdPreview, summary, formattedReply);
                    } catch (IOException ioe) {
                        renderer.printWarning("The AI audit log could not be saved: " + ioe.getMessage());
                    }

                } catch (AIServiceException ase) {
                    renderer.printWarning("AI Service Notice: " + ase.getMessage());
                    System.out.println("Engaging mandatory 5-step clinical counselling fallback checklist:");
                    String[] fallback = AIHelper.getHardcodedChecklist();
                    renderer.renderPanel("STANDARD 5-STEP CLINICAL COUNSELLING CHECKLIST", fallback);
                    aiUsed = false;
                }
            } else {
                System.out.println("Engaging standard 5-step clinical counselling checklist:");
                String[] fallback = AIHelper.getHardcodedChecklist();
                renderer.renderPanel("STANDARD 5-STEP CLINICAL COUNSELLING CHECKLIST", fallback);
            }
        }

        // ---------------------------------------------------------------------
        // STEP 4: CONFIRM & RECEIPT
        // ---------------------------------------------------------------------
        renderer.renderSectionStep(4, 4, "Transaction Verification & Slip Generation");
        String slipId = app.generateSlipId();
        String today = LocalDate.now().toString();

        String[] summaryLines = new String[]{
            "Receipt Slip ID:          " + slipId,
            "Intake Date:              " + today,
            "Attending Pharmacist:     " + pharmacist.getName() + " (" + pharmacist.getStaffId() + ")",
            "Pen Units Returned:       " + penCount,
            "Needles Returned:         " + needleCount,
            "Needle Attached Breach:   " + (needleAttached ? "YES (Enforced Never-Refuse to Sharps)" : "NO (Clean Separation)"),
            "Clinical Wastage Class:   " + derivedWastage,
            "Target Sharps Container:  " + (targetSharps != null ? targetSharps.getContainerId() : "N/A"),
            "Target Pen-Body Stream:   " + (targetPenBody != null ? targetPenBody.getContainerId() : (needleAttached ? "ROUTED_TO_SHARPS" : "N/A")),
            "Counselling Session:      " + (counselled ? "COMPLETED" : "DECLINED"),
            "AI Advisory Engaged:      " + (aiUsed ? "YES" : "NO")
        };
        renderer.renderPanel("RETURN TRANSACTION PREVIEW", summaryLines);

        boolean confirm = reader.readYesNo("\nCommit this return transaction to secure ledger? (Y/N): ");
        if (!confirm) {
            renderer.printWarning("Return transaction cancelled. No data or container counts were modified.");
            return;
        }

        try {
            ReturnRecord record = app.processReturnIntake(slipId, today, pharmacist, reason, condition, expiry,
                    penCount, needleCount, needleAttached, incidentNote, counselled, aiUsed,
                    targetSharps, targetPenBody);

            renderer.printSuccess("Transaction committed successfully to persistent storage!");
            System.out.println(record);
            reader.readLine("\nPress Enter to return to menu...");

        } catch (Exception e) {
            renderer.printError("Failed to record return transaction: " + e.getMessage());
        }
    }

    private SharpsContainer handleSharpsContainerFull(int count) {
        renderer.printWarning("Active Sharps container is full or cannot accept " + count + " items.");
        System.out.println("  1. Switch to another existing ACTIVE Sharps container");
        System.out.println("  2. Create and deploy a new Sharps container");
        System.out.println("  0. Cancel intake");

        int opt = reader.readInt("Choice > ", 0, 2);
        if (opt == 1) {
            for (int i = 0; i < app.getContainerCount(); i++) {
                CollectionContainer c = app.getContainers()[i];
                if (c instanceof SharpsContainer && "ACTIVE".equalsIgnoreCase(c.getStatus()) && c.canAccept(count)) {
                    renderer.printSuccess("Switched to container " + c.getContainerId());
                    return (SharpsContainer) c;
                }
            }
            renderer.printError("No other active Sharps container has sufficient capacity.");
            return handleSharpsContainerFull(count);
        } else if (opt == 2) {
            int cap = reader.readInt("Enter capacity for new Sharps container (e.g. 50, 100): ", 20, 500);
            try {
                SharpsContainer sc = app.createNewSharpsContainer(cap);
                renderer.printSuccess("Created new active Sharps container: " + sc.getContainerId());
                return sc;
            } catch (ContainerFullException | IOException e) {
                renderer.printError("Could not create the container: " + e.getMessage());
                return null;
            }
        }
        return null;
    }

    private PenBodyContainer handlePenBodyContainerFull(int count) {
        renderer.printWarning("Active Pen-Body container is full or cannot accept " + count + " items.");
        System.out.println("  1. Switch to another existing ACTIVE Pen-Body container");
        System.out.println("  2. Create and deploy a new Pen-Body container");
        System.out.println("  0. Cancel intake");

        int opt = reader.readInt("Choice > ", 0, 2);
        if (opt == 1) {
            for (int i = 0; i < app.getContainerCount(); i++) {
                CollectionContainer c = app.getContainers()[i];
                if (c instanceof PenBodyContainer && "ACTIVE".equalsIgnoreCase(c.getStatus()) && c.canAccept(count)) {
                    renderer.printSuccess("Switched to container " + c.getContainerId());
                    return (PenBodyContainer) c;
                }
            }
            renderer.printError("No other active Pen-Body container has sufficient capacity.");
            return handlePenBodyContainerFull(count);
        } else if (opt == 2) {
            int cap = reader.readInt("Enter capacity for new Pen-Body container (e.g. 100, 200): ", 20, 1000);
            try {
                PenBodyContainer pbc = app.createNewPenBodyContainer(cap);
                renderer.printSuccess("Created new active Pen-Body container: " + pbc.getContainerId());
                return pbc;
            } catch (ContainerFullException | IOException e) {
                renderer.printError("Could not create the container: " + e.getMessage());
                return null;
            }
        }
        return null;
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
            String[] questions = app.getAiHelper().generateCounsellingQuestions(reason, cond, exp, note);
            renderer.renderPanel("ADVISORY CLINICAL QUESTIONS", questions);
        } catch (AIServiceException e) {
            renderer.printWarning("AI Service Unavailable: " + e.getMessage());
            renderer.renderPanel("STANDARD 5-STEP CLINICAL CHECKLIST", AIHelper.getHardcodedChecklist());
        }
        reader.readLine("\nPress Enter to return to menu...");
    }

    private void sealContainerForPickup() {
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
            String oldDate = c.getSealedDate(), oldStatus = c.getStatus();
            c.seal(today);
            try {
                app.saveContainers();
                renderer.printSuccess("Container " + id + " successfully SEALED on " + today + ". Ready for courier pickup.");
            } catch (IOException e) {
                c.setStatus(oldStatus);
                c.setSealedDate(oldDate);
                renderer.printError("Could not save, so the container was not sealed: " + e.getMessage());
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

    // =========================================================================
    // PHARMACY MANAGER WORKFLOWS
    // =========================================================================

    public void runManagerMenu(PharmacyManager manager) {
        boolean active = true;
        while (active) {
            renderer.renderHeader(app.getBranchId(), manager.getName(), manager.getRole());
            String[] options = new String[]{
                "1. Manage Containers (View Dashboard / Add New / Seal)",
                "2. Record Contractor Pickup & Generate Manifest",
                "3. Export Monthly Reconciliation Audit Report",
                "4. Export Branch Consolidation File",
                "5. Import & Merge External Branch Consolidation File",
                "0. Logout to Main Menu"
            };
            renderer.renderMenu("PHARMACY MANAGER LOGISTICS PORTAL", options, "Select option (0-5)");

            int choice = reader.readInt("Choice > ", 0, 5);
            switch (choice) {
                case 1:
                    manageContainersManager();
                    break;
                case 2:
                    recordContractorPickup(manager);
                    break;
                case 3:
                    exportMonthlyReport();
                    break;
                case 4:
                    exportBranchConsolidation();
                    break;
                case 5:
                    importBranchConsolidation();
                    break;
                case 0:
                    renderer.printSuccess("Logged out from Manager Portal.");
                    active = false;
                    break;
            }
        }
    }

    private void manageContainersManager() {
        renderer.renderContainerDashboard(app.getContainers(), app.getContainerCount());
        System.out.println("\nOptions: [1] Deploy New Container  [2] Seal Active Container  [0] Back");
        int opt = reader.readInt("Choice > ", 0, 2);
        if (opt == 1) {
            String type = reader.readChoice("Select Type [SHARPS / PENBODY]: ", new String[]{"SHARPS", "PENBODY"});
            int cap = reader.readInt("Enter Unit Capacity (20-1000): ", 20, 1000);
            try {
                if ("SHARPS".equalsIgnoreCase(type)) {
                    SharpsContainer sc = app.createNewSharpsContainer(cap);
                    renderer.printSuccess("Deployed new container: " + sc.getContainerId());
                } else {
                    PenBodyContainer pbc = app.createNewPenBodyContainer(cap);
                    renderer.printSuccess("Deployed new container: " + pbc.getContainerId());
                }
            } catch (ContainerFullException | IOException e) {
                renderer.printError("Could not deploy the container: " + e.getMessage());
            }
        } else if (opt == 2) {
            sealContainerForPickup();
        }
    }

    private void recordContractorPickup(PharmacyManager manager) {
        renderer.renderSectionStep(1, 1, "Contractor Waste Pickup & Manifest Dispatch");
        renderer.renderContainerDashboard(app.getContainers(), app.getContainerCount());

        String contId = reader.readNonEmpty("Enter Container ID for pickup (or 0 to back): ", 20);
        if (contId.equals("0")) return;

        CollectionContainer container = app.findContainer(contId);
        if (container == null) {
            renderer.printError("Container " + contId + " not found.");
            return;
        }

        String contractor = reader.readNonEmpty("Enter Licensed Waste Contractor Name (e.g. EcoMediCare Logistics): ", 40);
        String today = LocalDate.now().toString();

        try {
            ManifestReport manifest = app.dispatchContainerPickup(contId, contractor, manager, today);
            renderer.printSuccess("Consignment manifest generated and persisted to reports/ directory!");
            System.out.println("\n" + manifest.generate());
            reader.readLine("Press Enter to continue...");
        } catch (Exception e) {
            renderer.printError("Pickup dispatch failed: " + e.getMessage());
        }
    }

    private void exportMonthlyReport() {
        renderer.renderSectionStep(1, 1, "Generate & Export Monthly Audit Report");
        String month = reader.readDate("Enter Report Month (YYYY-MM) or press Enter for current");
        String filterMonth = month.length() >= 7 ? month.substring(0, 7) : "ALL";

        try {
            MonthlyReport rep = app.generateMonthlyReport(filterMonth);
            renderer.printSuccess("Monthly report generated and saved in reports/ folder!");
            System.out.println("\n" + rep.generate());
            reader.readLine("Press Enter to continue...");
        } catch (IOException e) {
            renderer.printError("Failed to generate monthly report: " + e.getMessage());
        }
    }

    private void exportBranchConsolidation() {
        renderer.renderSectionStep(1, 1, "Export Branch Consolidation File");
        String month = reader.readDate("Enter Target Month (YYYY-MM) or Enter for ALL");
        String targetMonth = month.length() >= 7 ? month.substring(0, 7) : "ALL";

        try {
            String path = app.getFileManager().exportConsolidation(targetMonth, app.getReturns(), app.getReturnCount(), app.getBranchId());
            renderer.printSuccess("Branch data exported successfully to: " + path);
            reader.readLine("Press Enter to continue...");
        } catch (IOException e) {
            renderer.printError("Export failed: " + e.getMessage());
        }
    }

    private void importBranchConsolidation() {
        renderer.renderSectionStep(1, 1, "Import & Merge External Branch Consolidation");
        String defaultPath = "data" + File.separator + "branch_export_sample.txt";
        String path = reader.readLine("Enter file path to import [Default: " + defaultPath + "]: ");
        if (path.isEmpty()) path = defaultPath;

        try {
            FileManager.ConsolidationImportResult res = app.getFileManager().importConsolidation(
                    path, app.getReturns(), app.getReturnCount());

            System.out.println("\n--- IMPORT INTEGRITY SUMMARY ---");
            System.out.printf("  Origin Branch:         %s\n", res.originBranch);
            System.out.printf("  Target Month:          %s\n", res.targetMonth);
            System.out.printf("  Declared Line Count:   %d\n", res.declaredCount);
            System.out.printf("  Valid Records Loaded:  %d\n", res.importedCount);
            System.out.printf("  Malformed Rows Skipped:%d\n", res.skippedMalformedCount);
            System.out.printf("  Duplicates Skipped:    %d\n", res.skippedDuplicateCount);

            if (res.errorCount > 0) {
                System.out.println("\nDiagnostic Error Summary:");
                for (int i = 0; i < res.errorCount; i++) {
                    renderer.printWarning("  " + res.errorLog[i]);
                }
            }

            ConsolidatedReport rep = new ConsolidatedReport("CONSOL-" + System.currentTimeMillis() % 100000,
                    LocalDate.now().toString(), app.getBranchId(), res.importedRecords, res.importedCount,
                    app.getCostPerPen(), path, 1, res.skippedDuplicateCount);

            System.out.println("\n" + rep.generate());

            if (res.importedCount > 0) {
                boolean merge = reader.readYesNo("Merge these " + res.importedCount + " imported records into local branch database? (Y/N): ");
                if (merge) {
                    int before = app.getReturnCount();
                    try {
                        for (int i = 0; i < res.importedCount; i++) {
                            app.addReturn(res.importedRecords[i]);
                        }
                        app.saveAll();
                        renderer.printSuccess("Consolidation merge completed! Total return ledger count: " + app.getReturnCount());
                    } catch (ContainerFullException | IOException e) {
                        app.discardReturnsAfter(before);
                        renderer.printError("Merge failed, nothing was changed: " + e.getMessage());
                    }
                }
            }
            reader.readLine("Press Enter to continue...");

        } catch (IOException e) {
            renderer.printError("Import operation failed: " + e.getMessage());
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
                "0. Logout to Main Menu"
            };
            renderer.renderMenu("SYSTEM ADMINISTRATOR AUDIT PORTAL", options, "Select option (0-4)");

            int choice = reader.readInt("Choice > ", 0, 4);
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
                case 0:
                    renderer.printSuccess("Logged out from Administrator Portal.");
                    active = false;
                    break;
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
            if (arr[i] != null) {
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
            "Contractor Pickup Manifests:         " + app.getPickupCount(),
            "Incident Reports Logged:             " + app.getIncidentCount()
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
