package penreturn;

import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Verification test harness executing the 4 required prompt test scenarios against AIHelper.
 * Evaluates responses against the strict clinical validation rules.
 */
public class PromptTest {

    public static void main(String[] args) {
        System.out.println("================================================================================");
        System.out.println("                PENRETURN AI ADVISORY PROMPT TEST SUITE                         ");
        System.out.println("================================================================================");

        FileManager fm = new FileManager();
        String apiKey = fm.getConfig("API_KEY", "");
        String apiUrl = fm.getConfig("API_URL", "https://api.ilmu.ai/v1/chat/completions");
        String model = fm.getConfig("MODEL", "ilmu-glm-5.3");

        System.out.println("Target API Endpoint: " + apiUrl);
        System.out.println("Target Model ID:     " + model);
        System.out.println("API Key Configured:  " + (!apiKey.isEmpty() ? "YES (Active)" : "NO (Empty)"));
        System.out.println("--------------------------------------------------------------------------------\n");

        AIHelper helper = new AIHelper(apiKey, apiUrl, model);

        LocalDate today = LocalDate.now();
        String later = YearMonth.from(today.plusYears(1)).toString(), earlier = YearMonth.from(today.minusMonths(2)).toString();
        String[][] testCases = new String[][]{
            {"SIDE_EFFECTS", "PARTIAL", later},
            {"NO_LONGER_NEEDED", "UNOPENED", later},
            {"EXPIRED", "UNOPENED", earlier},
            {"DOSE_CHANGE", "PARTIAL", "UNREADABLE"}
        };

        int totalPassed = 0;

        for (int i = 0; i < testCases.length; i++) {
            String reason = testCases[i][0];
            String condition = testCases[i][1];
            String expiry = testCases[i][2];

            System.out.printf("[TEST CASE %d] %s + %s + %s\n", (i + 1), reason, condition, expiry);

            try {
                PendingReturn visit = new PendingReturn("en", 0);
                visit.addGroup(new PendingReturn.Group("NO", 1, condition, expiry, reason));
                String[] questions = ClinicalValidator.validateAndExtractLines(helper.ask(AIHelper.counsellingPrompt(visit, today)));
                System.out.println("  Result: [PASS]");
                System.out.println("  Generated Questions:");
                for (int q = 0; q < questions.length; q++) {
                    System.out.println("    " + questions[q]);
                }
                totalPassed++;
            } catch (AIServiceException | ValidationException ase) {
                System.out.println("  Result: [FAIL / CAUGHT]");
                System.out.println("  Exception: " + ase.getMessage());
            }
            System.out.println();
        }

        System.out.println("================================================================================");
        System.out.printf("PROMPT SUITE SUMMARY: %d / %d TEST CASES PASSED CLINICAL VALIDATION\n",
                totalPassed, testCases.length);
        System.out.println("================================================================================");
    }
}
