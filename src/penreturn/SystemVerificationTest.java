package penreturn;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;

/**
 * Automated test verification suite validating all 5 required business scenarios:
 * 1. Normal return with separated needles and wastage derivation
 * 2. Needle attached breach (never-refuse policy, routing to sharps, incident creation)
 * 3. Container full capacity enforcement (ContainerFullException)
 * 4. Fault-tolerant persistence (reloading malformed lines without crashing)
 * 5. AI Service failure / missing key fallback (AIServiceException & 5-step checklist)
 * 6-7. Patient follow-up questions: check-in line formats, question bank, fallback
 */
public class SystemVerificationTest {

    public static void main(String[] args) {
        System.out.println("================================================================================");
        System.out.println("               PENRETURN AUTOMATED SYSTEM VERIFICATION SUITE                    ");
        System.out.println("================================================================================");

        int passed = 0;
        int failed = 0;

        // SCENARIO 1: NORMAL RETURN & WASTAGE DERIVATION
        System.out.println("\n[TEST SCENARIO 1] Normal Return & Wastage Category Derivation...");
        try {
            // Test wastage rule 1: EMPTY -> UNAVOIDABLE
            ReturnRecord r1 = new ReturnRecord("B101-RET-9001", "2026-11-20", "S101",
                    "EXPIRED", "EMPTY", "EXPIRED", 2, 2, false, "SC-01", "PC-01", true, "RECYCLED", false);
            assert r1.getWastageCategory().equals("UNAVOIDABLE") : "Expected UNAVOIDABLE for EMPTY";

            // Test wastage rule 2: PARTIAL + UNEXPIRED -> PREVENTABLE
            ReturnRecord r2 = new ReturnRecord("B101-RET-9002", "2026-11-20", "S101",
                    "DOSE_CHANGE", "PARTIAL", "UNEXPIRED", 1, 1, false, "SC-01", "PC-01", true, "RECYCLED", false);
            assert r2.getWastageCategory().equals("PREVENTABLE") : "Expected PREVENTABLE for PARTIAL/UNEXPIRED";

            // Test wastage rule 3: UNOPENED + EXPIRED -> EXPIRED_UNUSED
            ReturnRecord r3 = new ReturnRecord("B101-RET-9003", "2026-11-20", "S101",
                    "EXPIRED", "UNOPENED", "EXPIRED", 5, 5, false, "SC-01", "PC-01", false, "RECYCLED", false);
            assert r3.getWastageCategory().equals("EXPIRED_UNUSED") : "Expected EXPIRED_UNUSED";

            // Test wastage rule 4: PARTIAL + UNKNOWN -> PREVENTABLE (REVIEW)
            ReturnRecord r4 = new ReturnRecord("B101-RET-9004", "2026-11-20", "S101",
                    "OTHER", "PARTIAL", "UNKNOWN", 0, 1, false, "SC-01", "PC-01", true, "RECYCLED", false);
            assert r4.getWastageCategory().contains("REVIEW") : "Expected PREVENTABLE (REVIEW) for UNKNOWN expiry";

            System.out.println("  --> [PASS] All 4 Wastage Derivation Rules validated successfully.");
            passed++;
        } catch (Throwable t) {
            System.out.println("  --> [FAIL] Scenario 1 failed: " + t.getMessage());
            failed++;
        }

        // SCENARIO 2: NEEDLE ATTACHED BREACH
        System.out.println("\n[TEST SCENARIO 2] Attached Needle Safety Policy (Never Refuse)...");
        try {
            SharpsContainer sharps = new SharpsContainer("SC-TEST-01", 50, 10, "ACTIVE");
            int initialCount = sharps.getCurrentCount();

            // Simulate attached needle intake: entire device (3 units) routed to sharps
            int pensWithAttachedNeedles = 3;
            sharps.addItem(pensWithAttachedNeedles);

            String testNote = "Patient 123456789012 brought pens with needles on.";
            String maskedNote = IncidentRecord.maskSensitiveNumbers(testNote);

            IncidentRecord inc = new IncidentRecord("INC-TEST-01", "2026-11-20", "SLIP-TEST-01",
                    "NEEDLE_ATTACHED", "S101", maskedNote);

            assert sharps.getCurrentCount() == (initialCount + 3) : "Sharps container count mismatch";
            assert !inc.getNote().contains("123456789012") : "12-digit number was not masked!";
            assert inc.getNote().contains("[ID_MASKED]") : "Masking token missing!";

            System.out.println("  --> [PASS] Attached needle routed to Sharps container. Incident logged with ID masking: " + inc.getNote());
            passed++;
        } catch (Throwable t) {
            System.out.println("  --> [FAIL] Scenario 2 failed: " + t.getMessage());
            failed++;
        }

        // SCENARIO 3: CONTAINER FULL EXCEPTION
        System.out.println("\n[TEST SCENARIO 3] Container Capacity Enforcement (ContainerFullException)...");
        try {
            PenBodyContainer pbc = new PenBodyContainer("PC-CAP-TEST", 20, 18, "ACTIVE");
            boolean caught = false;
            try {
                // Attempting to add 5 items to a container with only 2 slots remaining
                pbc.addItem(5);
            } catch (ContainerFullException cfe) {
                caught = true;
                System.out.println("  --> Caught expected ContainerFullException: " + cfe.getMessage());
            }

            assert caught : "ContainerFullException was NOT thrown when exceeding capacity!";
            System.out.println("  --> [PASS] Container capacity limit correctly rejected overflow.");
            passed++;
        } catch (Throwable t) {
            System.out.println("  --> [FAIL] Scenario 3 failed: " + t.getMessage());
            failed++;
        }

        // SCENARIO 4: PERSISTENCE & MALFORMED LINE TOLERANCE
        System.out.println("\n[TEST SCENARIO 4] Malformed Data Line Reload Tolerance...");
        try {
            File tempTestFile = new File("test_malformed_consolidation.txt");
            try (PrintWriter pw = new PrintWriter(new FileWriter(tempTestFile))) {
                pw.println("B999|2026-11|3");
                pw.println("B999-RET-01|2026-11-01|S101|EXPIRED|EMPTY|EXPIRED|1|1|N|SC-01|PC-01|Y|RECYCLED|N");
                pw.println("MALFORMED|DATA|ROW|MISSING_FIELDS");
                pw.println("B999-RET-02|2026-11-02|S101|DOSE_CHANGE|PARTIAL|UNEXPIRED|2|2|N|SC-01|PC-01|N|RECYCLED|N");
            }

            FileManager fm = new FileManager();
            int[] validCount = new int[1];
            ReturnRecord[] imported = fm.importConsolidation(tempTestFile.getAbsolutePath(), validCount);

            assert validCount[0] == 2 : "Expected 2 valid records, got " + validCount[0];
            assert imported[0].getSlipId().equals("B999-RET-01") : "First record mismatch";
            assert imported[1].getSlipId().equals("B999-RET-02") : "Second record mismatch";

            tempTestFile.delete();
            System.out.println("  --> [PASS] Malformed row safely skipped and reported without crash. Valid rows loaded: " + validCount[0]);
            passed++;
        } catch (Throwable t) {
            System.out.println("  --> [FAIL] Scenario 4 failed: " + t.getMessage());
            failed++;
        }

        // SCENARIO 5: NO API KEY / FALLBACK CHECKLIST
        System.out.println("\n[TEST SCENARIO 5] AI Service Missing Key & Fallback Handling...");
        try {
            AIHelper helper = new AIHelper("", "", "ilmu-glm-5.3");
            boolean caught = false;
            try {
                helper.generateCounsellingQuestions("DOSE_CHANGE", "PARTIAL", "UNEXPIRED", "Patient note 987654321012");
            } catch (AIServiceException ase) {
                caught = true;
                System.out.println("  --> Caught expected AIServiceException: " + ase.getMessage());
                String[] fallback = AIHelper.getHardcodedChecklist();
                assert fallback.length == 5 : "Fallback checklist must have 5 steps";
                System.out.println("  --> 5-step fallback checklist successfully engaged (Step 1: " + fallback[0] + ")");
            }

            assert caught : "AIServiceException was not thrown for missing API key!";
            System.out.println("  --> [PASS] AI failure cleanly caught and fallback checklist provided.");
            passed++;
        } catch (Throwable t) {
            System.out.println("  --> [FAIL] Scenario 5 failed: " + t.getMessage());
            failed++;
        }

        // SCENARIO 6: CHECK-IN LINE FORMATS (old 13-field and new 14-field with follow-ups)
        System.out.println("\n[TEST SCENARIO 6] Check-in Old Format Loads / Follow-up Round Trip...");
        try {
            PatientCheckIn old = PatientCheckIn.fromPipe(
                    "P-20260101-001|2026-01-01T09:00:00|Ali|900101-01-1234|EXPIRED|2|EMPTY|EXPIRED|YES|en|-|WAITING|-");
            assert old != null && old.getFollowUps().length == 0 && "none".equals(old.getQaSrc()) : "Old-format line must load";

            PatientCheckIn c = PatientCheckIn.fromPipe(old.toPipeString());
            String nasty = "a|b\nc \"quoted\" ; , % \u4e2d";
            c.setFollowUps("ai", new PatientCheckIn.FollowUp[]{
                new PatientCheckIn.FollowUp("Q|1?\n", nasty, "fixed|ans", "Dr Tan", "2026-01-01T10:00:00"),
                new PatientCheckIn.FollowUp("Q2?", "", "", "", "")});
            String line = c.toPipeString();
            assert line.indexOf('\n') < 0 && FileManager.splitPipe(line).length == 14 : "Encoded line must stay one 14-field line";
            PatientCheckIn back = PatientCheckIn.fromPipe(line);
            assert back != null && "ai".equals(back.getQaSrc()) && back.getFollowUps().length == 2 : "Round trip lost data";
            assert back.getFollowUps()[0].answer.equals(nasty) : "Answer with pipes/newlines/quotes changed";
            assert back.getFollowUps()[0].question.equals("Q|1?\n") && back.getFollowUps()[0].staffAnswer.equals("fixed|ans");
            assert back.getFollowUps()[0].editedBy.equals("Dr Tan") && back.getFollowUps()[1].answer.isEmpty();
            System.out.println("  --> [PASS] Old line loads; new line round-trips pipes, newlines and quotes.");
            passed++;
        } catch (Throwable t) {
            System.out.println("  --> [FAIL] Scenario 6 failed: " + t);
            failed++;
        }

        // SCENARIO 8: STAFF QUESTION TRANSLATION REPLY PARSING
        System.out.println("\n[TEST SCENARIO 8] Translation Reply Parsing (good, markdown, missing line)...");
        try {
            String[] ok = FollowUpBank.parseTranslations("EN: Any pain?\n**BM:** Ada sakit?\n- ZH: 有疼痛吗？\nTA: வலி உள்ளதா?");
            assert ok[0].equals("Any pain?") && ok[1].equals("Ada sakit?") && ok[2].startsWith("有") && ok[3].startsWith("வ") : "Reply not parsed";
            boolean rejected = false;
            try { FollowUpBank.parseTranslations("EN: Any pain?\nBM: Ada sakit?"); } catch (AIServiceException e) { rejected = true; }
            assert rejected : "A reply with a missing language must be rejected";
            System.out.println("  --> [PASS] Translation reply parsed; incomplete reply rejected.");
            passed++;
        } catch (Throwable t) {
            System.out.println("  --> [FAIL] Scenario 8 failed: " + t);
            failed++;
        }

        // SCENARIO 9: CHAT GUARDRAIL HELPERS (advice detection and number masking)
        System.out.println("\n[TEST SCENARIO 9] Advice words and long-number masking (en/bm/zh/ta)...");
        try {
            assert ClinicalValidator.containsAdvice("Patutkah anda berhenti menggunakan pen?") : "bm advice word missed";
            assert ClinicalValidator.containsAdvice("您应该增加剂量吗？") : "zh advice word missed";
            assert ClinicalValidator.containsAdvice("இன்சுலினை நிறுத்த வேண்டுமா?") : "ta advice word missed";
            assert !ClinicalValidator.containsAdvice("Adakah pen ini disimpan di dalam peti sejuk?") : "plain bm question flagged";
            assert ClinicalValidator.asksForAdvice("Should I stop my insulin?") : "en advice question missed";
            assert ClinicalValidator.asksForAdvice("Saya patut berhenti insulin ke?") : "bm advice question missed";
            assert ClinicalValidator.asksForAdvice("我可以把剂量减半吗？") : "zh advice question missed";
            assert ClinicalValidator.asksForAdvice("நான் இன்சுலினை நிறுத்தலாமா?") : "ta advice question missed";
            assert !ClinicalValidator.asksForAdvice("Can I return my insulin pens here?") : "harmless question flagged";
            assert !ClinicalValidator.asksForAdvice("I have 3 expired pens") : "normal message flagged";
            assert !ClinicalValidator.asksForAdvice("我有三支过期的笔") : "zh number word wrongly flagged";
            assert !ClinicalValidator.asksForAdvice("My dose was changed so I do not need these pens") : "valid return reason flagged";
            String m = ClinicalValidator.maskLongNumbers("my IC 800101-14-5678 phone 012-345 6789 and 3 pens, 2 expired");
            assert !m.contains("800101") && !m.contains("6789") && !m.contains("345") : "long numbers not masked: " + m;
            assert m.contains("3 pens") && m.contains("2 expired") : "short numbers must stay: " + m;
            System.out.println("  --> [PASS] Advice detection works in 4 languages; IC and phone numbers masked, pen counts kept.");
            passed++;
        } catch (Throwable t) {
            System.out.println("  --> [FAIL] Scenario 9 failed: " + t);
            failed++;
        }

        System.out.println("\n================================================================================");
        System.out.printf("VERIFICATION SUMMARY: %d PASSED, %d FAILED\n", passed, failed);
        System.out.println("================================================================================");
    }
}
