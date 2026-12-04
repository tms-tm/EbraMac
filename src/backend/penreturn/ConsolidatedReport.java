package penreturn;

/**
 * Consolidation report (spec 5.9, M7): this branch's month combined with up to 5 imported export
 * files. Report only: nothing here touches local data. Each slip ID is counted once (this branch
 * first, then the files in the order given). Totals follow the 5.8 rules.
 */
public class ConsolidatedReport extends Report {
    public static final int MAX_FILES = 5;
    /** Spec 7: most imported records held at once. */
    public static final int MAX_RECORDS = 1000;

    private final String month;
    private final double costPerPen;
    private final boolean costIsDefault;

    private final String[] branches = new String[MAX_FILES + 1];
    private final MonthlyReport.Totals[] totals = new MonthlyReport.Totals[MAX_FILES + 1];
    private int branchCount = 0;
    private final MonthlyReport.Totals overall = new MonthlyReport.Totals();
    private final StringBuilder fileNotes = new StringBuilder();
    private final String[] seen;
    private int seenCount = 0;
    private int importedCount = 0;
    private int duplicates = 0;

    ConsolidatedReport(String reportId, String generatedDate, String branchId, String month,
                       ReturnRecord[] local, int localCount, FileManager.ImportFile[] files,
                       double costPerPen, boolean costIsDefault) {
        super(reportId, generatedDate, branchId);
        this.month = month;
        this.costPerPen = costPerPen;
        this.costIsDefault = costIsDefault;
        this.seen = new String[localCount + MAX_RECORDS];

        MonthlyReport.Totals own = branch(branchId);
        for (int i = 0; i < localCount; i++)
            if (local[i] != null && local[i].getDate().startsWith(month + "-")) count(local[i], own);
        for (int i = 0; i < files.length; i++) include(files[i]);
    }

    private MonthlyReport.Totals branch(String name) {
        branches[branchCount] = name;
        return totals[branchCount++] = new MonthlyReport.Totals();
    }

    /** False when the slip ID was already counted. */
    private boolean count(ReturnRecord r, MonthlyReport.Totals t) {
        for (int i = 0; i < seenCount; i++) if (seen[i].equalsIgnoreCase(r.getSlipId())) return false;
        seen[seenCount++] = r.getSlipId();
        t.add(r);
        overall.add(r);
        return true;
    }

    private void include(FileManager.ImportFile f) {
        String why = f.rejected;
        if (why == null && f.branch.equalsIgnoreCase(branchId)) why = "it is from this branch (" + branchId + ")";
        for (int i = 1; why == null && i < branchCount; i++)
            if (branches[i].equalsIgnoreCase(f.branch)) why = "branch " + f.branch + " was already imported";
        if (why == null && importedCount + f.count > MAX_RECORDS)
            why = "it would take the imported records past the limit of " + MAX_RECORDS;
        if (why != null) {
            fileNotes.append("  ").append(f.name).append(": REJECTED, ").append(why).append('\n');
            return;
        }
        importedCount += f.count;
        MonthlyReport.Totals t = branch(f.branch);
        int repeated = 0;
        StringBuilder dup = new StringBuilder();
        for (int i = 0; i < f.count; i++) {
            if (count(f.records[i], t)) continue;
            repeated++;
            dup.append("    duplicate slip ID counted once: ").append(f.records[i].getSlipId()).append('\n');
        }
        duplicates += repeated;
        fileNotes.append("  ").append(f.name).append(": branch ").append(f.branch).append(", ").append(f.count - repeated)
                .append(" records counted, ").append(f.skippedCount).append(" malformed, ").append(repeated).append(" duplicate\n");
        if (f.dataLines != f.declared)
            fileNotes.append("    WARNING: header count mismatch, declared ").append(f.declared).append(", found ").append(f.dataLines).append('\n');
        fileNotes.append(f.skipped).append(dup);
    }

    public String getFileName() { return "consolidated_" + month + ".txt"; }
    MonthlyReport.Totals getOverall() { return overall; }
    int getBranchCount() { return branchCount; }
    int getDuplicateCount() { return duplicates; }

    ReportSummary summaryInput() {
        ReportSummary s = new ReportSummary("Consolidation summary, branches=" + branchCount + ",", month, costPerPen);
        for (int i = 0; i < branchCount; i++) {
            s.branch(branches[i]);
            totals[i].write(s.figures, costPerPen);
        }
        s.figures.append("\nOVERALL (").append(branchCount).append(" branches)\n");
        overall.write(s.figures, costPerPen);
        return s;
    }

    @Override
    public String generate() {
        StringBuilder sb = new StringBuilder();
        sb.append("PENRETURN CONSOLIDATED REPORT ").append(month).append('\n');
        sb.append("Prepared by branch: ").append(branchId).append("   Report: ").append(reportId).append("   Generated: ").append(generatedDate).append('\n');
        sb.append(MonthlyReport.Totals.priceNote(costPerPen, costIsDefault));
        sb.append("Report only: local data is not changed. Export files hold returns only, so incidents,\n");
        sb.append("pickups and fill levels are not included.\n");
        sb.append("\nIMPORT FILES\n").append(fileNotes.length() == 0 ? "  (none)\n" : fileNotes.toString());
        sb.append("Duplicate slip IDs in total: ").append(duplicates).append('\n');
        for (int i = 0; i < branchCount; i++) {
            sb.append("\nBRANCH ").append(branches[i]).append(i == 0 ? " (this branch)" : "").append('\n');
            totals[i].write(sb, costPerPen);
        }
        sb.append("\nOVERALL (").append(branchCount).append(" branches)\n");
        overall.write(sb, costPerPen);
        sb.append("\nReturned products are never reissued.\n");
        return sb.toString();
    }
}
