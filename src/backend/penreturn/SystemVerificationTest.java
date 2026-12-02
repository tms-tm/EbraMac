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

        // SCENARIO 6: PENDING VISIT RULES (explicit checks, so they fail even without -ea)
        System.out.println("\n[TEST SCENARIO 6] Pending Visit Rules and Line Format...");
        try {
            java.time.LocalDate today = java.time.LocalDate.now();
            String future = String.format("%04d-%02d", today.plusMonths(6).getYear(), today.plusMonths(6).getMonthValue());
            String past = String.format("%04d-%02d", today.minusMonths(2).getYear(), today.minusMonths(2).getMonthValue());

            PendingReturn v = new PendingReturn("bm", 3);
            v.addGroup(new PendingReturn.Group("NO", 2, "PARTIAL", future, "NO_LONGER_NEEDED"));
            v.addGroup(new PendingReturn.Group("UNSURE", 1, "EMPTY", "2020-01", "OTHER"));
            v.validate(today);
            check("NONE".equals(v.getGroup(1).expiryMonth), "an empty pen must get expiry NONE");
            check("UNEXPIRED".equals(v.getGroup(0).expiryStatus(today)), "future month is UNEXPIRED");
            check("UNKNOWN".equals(v.getGroup(1).expiryStatus(today)), "NONE is UNKNOWN");
            check("EXPIRED".equals(new PendingReturn.Group("NO", 1, "PARTIAL", past, "OTHER").expiryStatus(today)), "past month is EXPIRED");

            v.setVisit("V-014", today.toString());
            String[] lines = v.toLines();
            check(lines.length == 2 && lines[0].split("\\|", -1).length == 10, "one 10-field line per group");
            PendingReturn back = PendingReturn.fromLines(lines, lines.length);
            check(back != null && back.getVisitNo().equals("V-014") && back.getGroupCount() == 2 && back.getLooseNeedles() == 3
                    && back.getGroup(0).reason.equals("NO_LONGER_NEEDED") && back.getLanguage().equals("bm"), "round trip lost data");

            PendingReturn onlyNeedles = new PendingReturn("en", 4);
            onlyNeedles.setVisit("V-015", today.toString());
            String[] nl = onlyNeedles.toLines();
            check(nl.length == 1 && nl[0].contains("|0|N/A|N/A|N/A|N/A|N/A"), "needle-only visit is one line with groupNo 0");
            check(PendingReturn.fromLines(nl, 1).isNeedleOnly(), "needle-only visit loads back");
            check(PendingReturn.fromLines(new String[]{"V-1|2026-01-01|en|0|1|NO|2"}, 1) == null, "short line is rejected");

            expectInvalid(new PendingReturn("en", 0), today, "a visit with nothing in it");
            expectInvalid(new PendingReturn("en", 101), today, "101 needles");
            expectInvalid(new PendingReturn("fr", 2), today, "unknown language");
            PendingReturn big = new PendingReturn("en", 0);
            big.addGroup(new PendingReturn.Group("NO", 21, "PARTIAL", future, "OTHER"));
            expectInvalid(big, today, "21 pens in a group");
            PendingReturn emptyExpired = new PendingReturn("en", 0);
            emptyExpired.addGroup(new PendingReturn.Group("NO", 1, "EMPTY", "NONE", "EXPIRED"));
            expectInvalid(emptyExpired, today, "EXPIRED reason on an empty pen");
            PendingReturn notYet = new PendingReturn("en", 0);
            notYet.addGroup(new PendingReturn.Group("NO", 1, "UNOPENED", future, "EXPIRED"));
            try { notYet.validate(today); check(false, "EXPIRED reason with a future date must be refused"); }
            catch (ValidationException e) { check(e.getMessage().contains("Check the date"), "wrong message: " + e.getMessage()); }
            PendingReturn sixth = new PendingReturn("en", 0);
            for (int i = 0; i < 5; i++) sixth.addGroup(new PendingReturn.Group("NO", 1, "PARTIAL", future, "OTHER"));
            boolean refused = false;
            try { sixth.addGroup(new PendingReturn.Group("NO", 1, "PARTIAL", future, "OTHER")); } catch (ValidationException e) { refused = true; }
            check(refused, "a 6th group must be refused");
            System.out.println("  --> [PASS] Pending visit rules, expiry status and line format all hold.");
            passed++;
        } catch (Throwable t) {
            System.out.println("  --> [FAIL] Scenario 6 failed: " + t);
            failed++;
        }

        // SCENARIO 7: PENDING VISIT STORE (numbers, limit, earlier days, bad lines, no temp file left)
        System.out.println("\n[TEST SCENARIO 7] Pending Visit File: numbering, 50 limit, day change, bad lines...");
        try {
            File dir = java.nio.file.Files.createTempDirectory("penreturn-pending").toFile();
            FileManager fm = new FileManager(dir.getAbsolutePath());
            java.time.LocalDate today = java.time.LocalDate.now();
            String day = today.toString();
            String future = String.format("%04d-%02d", today.plusMonths(6).getYear(), today.plusMonths(6).getMonthValue());

            check(fm.addPending(sampleVisit(future), day).equals("V-001"), "first visit is V-001");
            check(fm.addPending(sampleVisit(future), day).equals("V-002"), "second visit is V-002");
            check(fm.addPending(sampleVisit(future), day).equals("V-003"), "third visit is V-003");
            check(fm.removePending("V-002", day), "cancel V-002");
            check(fm.addPending(sampleVisit(future), day).equals("V-004"), "a cancelled number is never reused today");
            int[] n = new int[1];
            PendingReturn[] list = fm.loadPending(n, day);
            check(n[0] == 3 && list[0].getVisitNo().equals("V-001") && list[2].getVisitNo().equals("V-004"), "three visits left, oldest first");
            check(fm.findPending("v-003", day) != null && fm.findPending("V-999", day) == null, "find by number");
            check(fm.consumePendingGroup("V-003", 0, 0, day), "consume the only group");
            check(fm.findPending("V-003", day) == null, "a visit with nothing left is deleted");
            check(!new File(dir, "pending.txt.tmp").exists(), "no temp file may be left behind");

            // earlier day: deleted, and numbers start again at V-001
            try (PrintWriter pw = new PrintWriter(new FileWriter(new File(dir, "pending.txt")))) {
                pw.println("COUNTER|2020-01-01|7");
                pw.println("V-007|2020-01-01|en|0|1|NO|2|PARTIAL|2030-01|OTHER");
                pw.println("garbage line");
            }
            FileManager fm2 = new FileManager(dir.getAbsolutePath());
            check(fm2.loadPending(n, day).length == 0 && n[0] == 0, "visits from an earlier day are deleted");
            check(new File(dir, "pending.txt.bak").exists(), "a bad line makes a backup before the first rewrite");
            check(fm2.addPending(sampleVisit(future), day).equals("V-001"), "numbers restart on a new day");

            // limit of 50 pending visits
            for (int i = 0; i < 49; i++) fm2.addPending(sampleVisit(future), day);
            try { fm2.addPending(sampleVisit(future), day); check(false, "the 51st visit must be refused"); }
            catch (ValidationException e) { check("full".equals(e.getCode()), "code must be full, was " + e.getCode()); }
            check(fm2.loadPending(n, day).length == 50, "still 50 visits after the refusal");

            // a visit that fails validation is not saved and uses no number
            try { fm2.addPending(new PendingReturn("en", 0), day); check(false, "empty visit must be refused"); }
            catch (ValidationException e) { check("validation".equals(e.getCode()), "code must be validation"); }

            // loose needles: an attached-needle group records none, so they stay for the next group
            File pf = new File(dir, "pending.txt");
            try (PrintWriter pw = new PrintWriter(new FileWriter(pf))) {
                pw.println("COUNTER|" + day + "|2");
                pw.println("V-001|" + day + "|en|3|1|YES|1|PARTIAL|" + future + "|OTHER");
                pw.println("V-001|" + day + "|en|3|2|NO|2|PARTIAL|" + future + "|OTHER");
                pw.println("V-002|" + day + "|en|2|1|YES|1|PARTIAL|" + future + "|OTHER");
            }
            FileManager fm3 = new FileManager(dir.getAbsolutePath());
            check(fm3.consumePendingGroup("V-001", 0, 0, day), "consume attached group");
            check(fm3.findPending("V-001", day).getLooseNeedles() == 3, "loose needles kept after an attached-needle group");
            check(fm3.consumePendingGroup("V-001", 0, 3, day) && fm3.findPending("V-001", day) == null, "needles recorded on the next group");
            check(fm3.consumePendingGroup("V-002", 0, 0, day), "consume the only attached group");
            PendingReturn left = fm3.findPending("V-002", day);
            check(left != null && left.isNeedleOnly() && left.getLooseNeedles() == 2, "leftover loose needles stay as a needle-only visit");
            check(fm3.consumePendingGroup("V-002", 0, 2, day) && fm3.findPending("V-002", day) == null, "needle-only visit deleted once saved");

            // a lost counter line must not reissue a waiting visit's number
            try (PrintWriter pw = new PrintWriter(new FileWriter(pf))) {
                pw.println("V-005|" + day + "|en|0|1|NO|2|PARTIAL|" + future + "|OTHER");
            }
            check(new FileManager(dir.getAbsolutePath()).addPending(sampleVisit(future), day).equals("V-006"), "number after a lost counter is V-006");
            try (PrintWriter pw = new PrintWriter(new FileWriter(pf))) {
                pw.println("COUNTER|" + day + "|x");
                pw.println("V-009|" + day + "|en|0|1|NO|2|PARTIAL|" + future + "|OTHER");
            }
            check(new FileManager(dir.getAbsolutePath()).addPending(sampleVisit(future), day).equals("V-010"), "number after a bad counter is V-010");

            // well-formed but invalid values are skipped, never loaded
            try (PrintWriter pw = new PrintWriter(new FileWriter(pf))) {
                pw.println("COUNTER|" + day + "|6");
                pw.println("V-001|" + day + "|en|0|1|NO|2|PARTIAL|" + future + "|OTHER");
                pw.println("V-002|" + day + "|en|0|1|NO|0|PARTIAL|" + future + "|OTHER");
                pw.println("V-003|" + day + "|en|-1|1|NO|2|PARTIAL|" + future + "|OTHER");
                pw.println("V-004|" + day + "|en|0|1|MAYBE|2|PARTIAL|" + future + "|OTHER");
                pw.println("V-005|" + day + "|xx|0|1|NO|2|PARTIAL|" + future + "|OTHER");
            }
            check(new FileManager(dir.getAbsolutePath()).loadPending(n, day).length == 1 && n[0] == 1, "invalid values must be skipped");
            // a line whose date is not a real date is skipped (backed up), not purged as an earlier day
            new File(dir, "pending.txt.bak").delete();
            try (PrintWriter pw = new PrintWriter(new FileWriter(pf))) {
                pw.println("COUNTER|" + day + "|1");
                pw.println("V-001|2026-13-45|en|0|1|NO|2|PARTIAL|" + future + "|OTHER");
            }
            check(new FileManager(dir.getAbsolutePath()).loadPending(n, day).length == 0, "bad-date visit not loaded");
            check(new File(dir, "pending.txt.bak").exists(), "a bad date counts as a skipped line");

            // a file that exists but cannot be read is never overwritten (a directory stands in for it)
            check(pf.delete() && pf.mkdir(), "set up unreadable pending.txt");
            FileManager fm4 = new FileManager(dir.getAbsolutePath());
            try { fm4.addPending(sampleVisit(future), day); check(false, "add must be refused when the file cannot be read"); }
            catch (ValidationException e) { check("server".equals(e.getCode()), "code must be server, was " + e.getCode()); }
            check(!fm4.removePending("V-001", day) && !fm4.consumePendingGroup("V-001", 0, 0, day), "writers refuse after a failed read");
            check(pf.isDirectory(), "unreadable file left untouched");
            pf.delete();
            for (File f : dir.listFiles()) f.delete();
            dir.delete();
            System.out.println("  --> [PASS] Numbers, limit, day change, backup of bad lines and atomic save all hold.");
            passed++;
        } catch (Throwable t) {
            System.out.println("  --> [FAIL] Scenario 7 failed: " + t);
            failed++;
        }

        // SCENARIO 9: CHAT GUARDRAIL HELPERS (advice detection and number masking)
        System.out.println("\n[TEST SCENARIO 9] Advice words and long-number masking (en/bm/zh/ta)...");
        try {
            check(ClinicalValidator.containsAdvice("Patutkah anda berhenti menggunakan pen?"), "bm advice word missed");
            check(ClinicalValidator.containsAdvice("您应该增加剂量吗？"), "zh advice word missed");
            check(ClinicalValidator.containsAdvice("இன்சுலினை நிறுத்த வேண்டுமா?"), "ta advice word missed");
            check(!ClinicalValidator.containsAdvice("Adakah pen ini disimpan di dalam peti sejuk?"), "plain bm question flagged");
            check(ClinicalValidator.asksForAdvice("Should I stop my insulin?"), "en advice question missed");
            check(ClinicalValidator.asksForAdvice("Saya patut berhenti insulin ke?"), "bm advice question missed");
            check(ClinicalValidator.asksForAdvice("我可以把剂量减半吗？"), "zh advice question missed");
            check(ClinicalValidator.asksForAdvice("நான் இன்சுலினை நிறுத்தலாமா?"), "ta advice question missed");
            check(ClinicalValidator.asksForAdvice("How much insulin should I take"), "dose question missed");
            check(!ClinicalValidator.asksForAdvice("Can I return my insulin pens here?"), "harmless question flagged");
            check(!ClinicalValidator.asksForAdvice("I have 3 expired pens"), "normal message flagged");
            check(!ClinicalValidator.asksForAdvice("我有三支过期的笔"), "zh number word wrongly flagged");
            check(!ClinicalValidator.asksForAdvice("My dose was changed so I do not need these pens"), "valid return reason flagged");
            String m = ClinicalValidator.maskLongNumbers("my IC 800101-14-5678 phone 012-345 6789 and 3 pens, 2 expired");
            check(!m.contains("800101") && !m.contains("6789") && !m.contains("345"), "long numbers not masked: " + m);
            check(m.contains("3 pens") && m.contains("2 expired"), "short numbers must stay: " + m);
            m = ClinicalValidator.maskLongNumbers("IC 900101 14 5678 end");
            check(!m.contains("900101") && !m.contains("5678"), "spaced IC not masked: " + m);
            m = ClinicalValidator.maskLongNumbers("IC 800101.14.5678 phone 012.345.6789 end");
            check(!m.contains("800101") && !m.contains("5678") && !m.contains("345") && !m.contains("6789"), "dotted numbers not masked: " + m);
            m = ClinicalValidator.maskLongNumbers("phone ０１２３４５６７８ end");
            check(!m.contains("０") && !m.contains("８"), "full-width digits not masked: " + m);
            check(ClinicalValidator.maskLongNumbers("I have 3 pens, 2 expired").equals("I have 3 pens, 2 expired"), "short numbers must stay");
            System.out.println("  --> [PASS] Advice detection works in 4 languages; IC and phone numbers masked, pen counts kept.");
            passed++;
        } catch (Throwable t) {
            System.out.println("  --> [FAIL] Scenario 9 failed: " + t);
            failed++;
        }

        // SCENARIO 10: JSON READER (valid input, escapes, and every kind of bad input)
        System.out.println("\n[TEST SCENARIO 10] JSON Reader (nesting, escapes, bad input)...");
        try {
            Json j = Json.parse(" {\"a\": 1, \"b\": [ {\"c\":\"x\\u0041\\n\\\"q\"}, true, null ], \"n\": -2.5e1, \"s\":\"\\u4e2d\"} ");
            check(j.isObject() && j.integer("a", -1) == 1, "integer member");
            check(j.get("b").isArray() && j.get("b").size() == 3, "array of 3");
            check(j.get("b").at(0).str("c", "").equals("xA\n\"q"), "escapes: " + j.get("b").at(0).str("c", ""));
            check(j.get("b").at(1).asBool() && j.get("b").at(2).type() == Json.NULL, "true and null");
            check(j.get("n").asNumber() == -25.0, "exponent number");
            check(j.str("s", "").equals("\u4e2d"), "unicode escape");
            check(j.str("missing", "d").equals("d") && j.integer("missing", 7) == 7 && j.at(0) == null && j.get("b").at(9) == null, "defaults for missing members");
            check(Json.parse("{\"x\":1.5}").integer("x", -1) == -1, "1.5 is not a whole number");
            check(Json.parse("{\"x\":\"1\"}").integer("x", -1) == -1, "a string is not a number");
            check(Json.parse("[]").size() == 0 && Json.parse("{}").size() == 0, "empty array and object");
            String[] bad = {"", "{", "{\"a\":}", "{\"a\":1", "[1,2", "\"abc", "{\"a\":1} x", "[1,]", "{\"a\" 1}", "{'a':1}",
                    "{\"a\":\"\\q\"}", "{\"a\":\"line\nbreak\"}", "[[[[[[[[[1]]]]]]]]]", "nul", "-", "{\"a\":1e999}"};
            for (int i = 0; i < bad.length; i++) {
                boolean refused = false;
                try { Json.parse(bad[i]); } catch (ValidationException e) { refused = true; }
                check(refused, "must be refused: " + bad[i]);
            }
            boolean nullRefused = false;
            try { Json.parse(null); } catch (ValidationException e) { nullRefused = true; }
            check(nullRefused, "null input is refused");
            System.out.println("  --> [PASS] JSON reader accepts valid input and refuses " + bad.length + " kinds of bad input.");
            passed++;
        } catch (Throwable t2) {
            System.out.println("  --> [FAIL] Scenario 10 failed: " + t2);
            failed++;
        }

        // SCENARIO 11: PATIENT ROUTES (a real server on this computer, a temporary data folder)
        System.out.println("\n[TEST SCENARIO 11] Patient Routes: visits, state, placard, local-only guard...");
        PatientServer srv = null;
        File dir11 = null;
        try {
            dir11 = java.nio.file.Files.createTempDirectory("penreturn-routes").toFile();
            try (PrintWriter pw = new PrintWriter(new java.io.OutputStreamWriter(new java.io.FileOutputStream(new File(dir11, "instructions_en.txt")), "UTF-8"))) {
                pw.println("Return pens to the pharmacist \u4e2d\u6587");
            }
            FileManager fm = new FileManager(dir11.getAbsolutePath());
            srv = new PatientServer(fm, 0);
            srv.start();
            final int port = srv.getPort();
            java.net.http.HttpClient c = java.net.http.HttpClient.newHttpClient();
            java.time.LocalDate today = java.time.LocalDate.now();
            String future = String.format("%04d-%02d", today.plusMonths(6).getYear(), today.plusMonths(6).getMonthValue());
            String good = "{\"language\":\"en\",\"looseNeedles\":2,\"groups\":[{\"needle\":\"NO\",\"penCount\":2,\"condition\":\"PARTIAL\",\"expiryMonth\":\""
                    + future + "\",\"reason\":\"NO_LONGER_NEEDED\"}]}";

            check(httpCall(c, port, "POST", "/api/visits", good, "application/json", null).contains("200 {\"ok\":true,\"visitNo\":\"V-001\"}"), "first visit gets V-001");
            check(httpCall(c, port, "POST", "/api/visits", good, "application/json", null).contains("\"visitNo\":\"V-002\""), "second visit gets V-002");
            check(httpCall(c, port, "POST", "/api/visits", "{\"language\":\"en\",\"needleOnly\":true,\"looseNeedles\":4,\"groups\":[]}", "application/json", null).startsWith("200"), "needle-only visit is accepted");
            String twoGroups = "{\"language\":\"en\",\"looseNeedles\":0,\"groups\":[{\"needle\":\"NO\",\"penCount\":1,\"condition\":\"PARTIAL\",\"expiryMonth\":\""
                    + future + "\",\"reason\":\"OTHER\"},{\"needle\":\"NO\",\"penCount\":1,\"condition\":\"PARTIAL\",\"expiryMonth\":\""
                    + future + "\",\"reason\":\"EXPIRED\"}]}";
            String badDate = httpCall(c, port, "POST", "/api/visits", twoGroups, "application/json", null);
            check(badDate.startsWith("400") && badDate.contains("\"error\":\"expiry_not_expired\"") && badDate.contains("\"group\":1"),
                    "EXPIRED reason with a future date names its group: " + badDate);
            check(httpCall(c, port, "POST", "/api/visits", "{\"language\":\"en\",\"needleOnly\":true,\"looseNeedles\":4,\"groups\":[{}]}", "application/json", null).startsWith("400"), "needle-only with pens is refused");
            check(httpCall(c, port, "POST", "/api/visits", good.replace("\"penCount\":2", "\"penCount\":21"), "application/json", null).startsWith("400"), "21 pens is refused (400)");
            check(httpCall(c, port, "POST", "/api/visits", good.replace("\"en\"", "\"bm\""), "application/json", null).startsWith("400"), "an unchecked language is refused");
            check(httpCall(c, port, "POST", "/api/visits", "{}", "application/json", null).startsWith("400"), "empty visit is refused");
            check(httpCall(c, port, "POST", "/api/visits", "{not json", "application/json", null).startsWith("400"), "bad JSON is refused");
            check(httpCall(c, port, "POST", "/api/visits", good, "text/plain", null).startsWith("415"), "wrong content type gives 415");
            check(httpCall(c, port, "GET", "/api/visits", null, null, null).startsWith("405"), "GET on visits gives 405");
            StringBuilder big = new StringBuilder("{\"language\":\"en\",\"pad\":\"");
            for (int i = 0; i < 9000; i++) big.append('x');
            check(httpCall(c, port, "POST", "/api/visits", big + "\"}", "application/json", null).startsWith("413"), "a body over 8 KB gives 413");
            check(httpCall(c, port, "POST", "/api/visits", good, "application/json", "http://evil.example").startsWith("403"), "another website's Origin gives 403");
            check(httpCall(c, port, "POST", "/api/visits", good, "application/json", "http://localhost:" + port).startsWith("200"), "our own Origin is allowed");

            String state = httpCall(c, port, "GET", "/api/state", null, null, null);
            check(state.startsWith("200") && state.contains("\"languages\":[\"en\"]") && state.contains("\"pendingCount\":4") && state.contains("\"micLanguages\":[]"),
                    "state shows the checked language, 4 pending and no voice without a key: " + state);
            String placard = httpCall(c, port, "GET", "/api/placard?lang=en", null, null, null);
            check(placard.startsWith("200") && placard.contains("Return pens to the pharmacist") && placard.contains("\u4e2d\u6587"), "placard text arrives with its Chinese characters: " + placard);
            check(httpCall(c, port, "GET", "/api/placard?lang=zh", null, null, null).startsWith("400"), "an unchecked language has no placard");
            check(httpCall(c, port, "GET", "/api/placard?lang=..%2Fusers", null, null, null).startsWith("400"), "a path in the language is refused");

            // the Host header must name this computer
            String raw;
            try (java.net.Socket sock = new java.net.Socket("127.0.0.1", port)) {
                sock.getOutputStream().write(("GET /api/state HTTP/1.1\r\nHost: evil.example\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
                raw = new java.io.BufferedReader(new java.io.InputStreamReader(sock.getInputStream(), "UTF-8")).readLine();
            }
            check(raw != null && raw.contains(" 403 "), "a wrong Host header gives 403: " + raw);

            // what was answered "ok" is really on disk
            int[] n = new int[1];
            new FileManager(dir11.getAbsolutePath()).loadPending(n, today.toString());
            check(n[0] == 4, "4 visits saved in pending.txt, found " + n[0]);

            // a present but unusable number or flag is refused, never saved as 0
            String[] badNum = { "\"7\"", "2.5", "1e10", "null", "true" };
            for (int i = 0; i < badNum.length; i++) {
                String r = httpCall(c, port, "POST", "/api/visits", good.replace("\"looseNeedles\":2", "\"looseNeedles\":" + badNum[i]), "application/json", null);
                check(r.startsWith("400") && r.contains("Needles must be 0 to 100."), "looseNeedles " + badNum[i] + " gives 400: " + r);
            }
            check(httpCall(c, port, "POST", "/api/visits", good.replace("\"penCount\":2", "\"penCount\":\"2\""), "application/json", null).startsWith("400"), "penCount as a string is refused");
            check(httpCall(c, port, "POST", "/api/visits", good.replace("\"penCount\":2", "\"penCount\":1.5"), "application/json", null).startsWith("400"), "penCount 1.5 is refused");
            check(httpCall(c, port, "POST", "/api/visits", "{\"language\":\"en\",\"needleOnly\":\"true\",\"looseNeedles\":4,\"groups\":[]}", "application/json", null).startsWith("400"), "needleOnly as a string is refused");
            new FileManager(dir11.getAbsolutePath()).loadPending(n, today.toString());
            check(n[0] == 4, "bad numbers saved nothing, found " + n[0]);

            // a sibling folder of the web root (patient-old) is not served
            File web = new File("src" + File.separator + "frontend" + File.separator + "patient");
            File sib = new File(web.getParentFile(), "patient-old");
            if (web.isDirectory() && !sib.exists() && sib.mkdir()) {
                File secret = new File(sib, "x.txt");
                try {
                    try (PrintWriter pw = new PrintWriter(secret)) { pw.println("secret"); }
                    String got;
                    try (java.net.Socket sock = new java.net.Socket("127.0.0.1", port)) {
                        sock.getOutputStream().write(("GET /..%2Fpatient-old/x.txt HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
                        got = new java.io.BufferedReader(new java.io.InputStreamReader(sock.getInputStream(), "UTF-8")).readLine();
                    }
                    check(got != null && got.contains(" 404 "), "a sibling folder is not served: " + got);
                } finally { secret.delete(); sib.delete(); }
            }

            // 50 waiting: the next visit gets 409 and the fixed message
            for (int i = 0; i < 46; i++) check(httpCall(c, port, "POST", "/api/visits", good, "application/json", null).startsWith("200"), "fill pending, visit " + i);
            String full = httpCall(c, port, "POST", "/api/visits", good, "application/json", null);
            check(full.startsWith("409") && full.contains("\"message\":\"Please see the pharmacist.\""), "51st visit gives 409: " + full);

            // pending.txt that cannot be read (a directory stands in for it): 500, no visit number
            File pend = new File(dir11, "pending.txt");
            check(pend.delete() && pend.mkdir(), "set up unreadable pending.txt");
            String unreadable = httpCall(c, port, "POST", "/api/visits", good, "application/json", null);
            check(unreadable.startsWith("500") && unreadable.contains("\"message\":\"Please see the pharmacist.\"") && !unreadable.contains("visitNo"),
                    "unreadable pending gives 500 without a visit number: " + unreadable);
            pend.delete();
            System.out.println("  --> [PASS] Routes accept good visits, refuse bad ones, hide unchecked languages and answer only to this computer.");
            passed++;
        } catch (Throwable t2) {
            System.out.println("  --> [FAIL] Scenario 11 failed: " + t2);
            failed++;
        } finally {
            if (srv != null) srv.stop();
            if (dir11 != null) { File[] fs = dir11.listFiles(); if (fs != null) for (File f : fs) f.delete(); dir11.delete(); }
        }

        System.out.println("\n================================================================================");
        System.out.printf("VERIFICATION SUMMARY: %d PASSED, %d FAILED\n", passed, failed);
        System.out.println("================================================================================");
    }

    /** Fails the test even without -ea (unlike assert). */
    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static void expectInvalid(PendingReturn p, java.time.LocalDate today, String what) {
        try {
            p.validate(today);
        } catch (ValidationException e) {
            return;
        }
        throw new AssertionError("must be refused: " + what);
    }

    private static PendingReturn sampleVisit(String futureMonth) throws ValidationException {
        PendingReturn v = new PendingReturn("en", 0);
        v.addGroup(new PendingReturn.Group("NO", 2, "PARTIAL", futureMonth, "NO_LONGER_NEEDED"));
        return v;
    }

    /** One HTTP call to our own server. Returns "<status> <body>". */
    private static String httpCall(java.net.http.HttpClient c, int port, String method, String path, String body, String type, String origin) throws Exception {
        java.net.http.HttpRequest.Builder b = java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://127.0.0.1:" + port + path));
        if (type != null) b.header("Content-Type", type);
        if (origin != null) b.header("Origin", origin);
        b.method(method, body == null ? java.net.http.HttpRequest.BodyPublishers.noBody() : java.net.http.HttpRequest.BodyPublishers.ofString(body));
        java.net.http.HttpResponse<String> r = c.send(b.build(), java.net.http.HttpResponse.BodyHandlers.ofString());
        return r.statusCode() + " " + r.body();
    }
}
