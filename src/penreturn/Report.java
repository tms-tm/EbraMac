package penreturn;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;

/**
 * Abstract base class for deterministic clinical and logistics reports.
 * Subclasses implement specific formatting algorithms via polymorphism.
 */
public abstract class Report {
    protected String reportId;
    protected String generatedDate;
    protected String branchId;

    public Report(String reportId, String generatedDate, String branchId) {
        this.reportId = reportId;
        this.generatedDate = generatedDate;
        this.branchId = branchId;
    }

    /**
     * Generates the deterministic formatted report text.
     *
     * @return Multi-line formatted report string
     */
    public abstract String generate();

    /**
     * Persists the generated report to a local text file.
     *
     * @param filePath Target output path
     * @throws IOException If file writing fails
     */
    public void saveToFile(String filePath) throws IOException {
        String content = generate();
        try (PrintWriter writer = new PrintWriter(new FileWriter(filePath))) {
            writer.print(content);
        }
    }

    public String getReportId() { return reportId; }
    public String getGeneratedDate() { return generatedDate; }
    public String getBranchId() { return branchId; }
}
