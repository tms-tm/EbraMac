package penreturn;

/**
 * Concrete report aggregating return metrics across multiple branches or regional networks.
 * Merges several branch export files into one unified audit statement with duplicate
 * detection, wastage breakdown, and financial loss calculations.
 *
 * ZERO checksum/hash dependencies.
 * Report footer explicitly notes non-reissue clinical policy.
 */
public class ConsolidatedReport extends Report {
    private final ReturnRecord[] returns;
    private final int returnCount;
    private final double costPerPen;
    private final String sourceDescription;
    private final int branchesConsolidated;
    private final int duplicateSkippedCount;

    public ConsolidatedReport(String reportId, String generatedDate, String branchId,
                              ReturnRecord[] returns, int returnCount,
                              double costPerPen, String sourceDescription,
                              int branchesConsolidated, int duplicateSkippedCount) {
        super(reportId, generatedDate, branchId);
        this.returns = returns;
        this.returnCount = returnCount;
        this.costPerPen = costPerPen;
        this.sourceDescription = sourceDescription != null ? sourceDescription : "Regional Consolidation";
        this.branchesConsolidated = branchesConsolidated;
        this.duplicateSkippedCount = duplicateSkippedCount;
    }

    public ConsolidatedReport(String reportId, String generatedDate, String branchId,
                              ReturnRecord[] returns, int returnCount,
                              double costPerPen, String sourceDescription) {
        this(reportId, generatedDate, branchId, returns, returnCount, costPerPen, sourceDescription, 1, 0);
    }

    @Override
    public String generate() {
        StringBuilder sb = new StringBuilder();
        sb.append("================================================================================\n");
        sb.append("                 MULTI-BRANCH REGIONAL CONSOLIDATION REPORT                     \n");
        sb.append("================================================================================\n");
        sb.append(String.format("Report Reference: %-30s Generated: %s\n", reportId, generatedDate));
        sb.append(String.format("Headquarters:     %-30s Source:    %s\n", branchId, sourceDescription));
        sb.append(String.format("Branches Merged:  %-30d Skipped Duplicates: %d\n", branchesConsolidated, duplicateSkippedCount));
        sb.append("--------------------------------------------------------------------------------\n\n");

        int totalPens = 0;
        int totalNeedles = 0;
        int wasteUnavoidable = 0;
        int wastePreventable = 0;
        int wasteExpiredUnused = 0;
        int wasteReview = 0;
        int attachedBreaches = 0;
        int counselledCount = 0;

        int liveCount = 0;
        for (int i = 0; i < returnCount; i++) {
            ReturnRecord r = returns[i];
            if (r == null || r.isVoided()) continue;
            liveCount++;
            totalPens += r.getPenBodyCount();
            totalNeedles += r.getNeedleCount();
            if (r.isNeedleAttached()) attachedBreaches++;
            if (r.isCounselled()) counselledCount++;

            String w = r.getWastageCategory();
            if ("UNAVOIDABLE".equalsIgnoreCase(w)) {
                wasteUnavoidable += r.getPenBodyCount();
            } else if ("EXPIRED_UNUSED".equalsIgnoreCase(w)) {
                wasteExpiredUnused += r.getPenBodyCount();
            } else if (w.contains("REVIEW")) {
                wasteReview += r.getPenBodyCount();
            } else {
                wastePreventable += r.getPenBodyCount();
            }
        }

        int totalPreventablePens = wastePreventable + wasteReview;
        double preventableRate = totalPens > 0 ? ((double) totalPreventablePens / totalPens) * 100.0 : 0.0;
        double financialLoss = totalPreventablePens * costPerPen;

        sb.append("1. REGIONAL LOGISTICS AGGREGATION:\n");
        sb.append(String.format("   Total Consolidated Transactions:     %d\n", liveCount));
        sb.append(String.format("   Total Pen Device Units Diverted:     %d\n", totalPens));
        sb.append(String.format("   Total Needles & Sharps Secured:      %d\n", totalNeedles));
        sb.append(String.format("   Needle-Attached Safety Incidents:    %d (Managed Under Safety Gate)\n", attachedBreaches));
        sb.append(String.format("   Clinical Counselling Consultations:  %d\n\n", counselledCount));

        sb.append("2. CONSOLIDATED WASTAGE CLASSIFICATION:\n");
        sb.append(String.format("   - [UNAVOIDABLE]    (Empty finished pens):       %d units\n", wasteUnavoidable));
        sb.append(String.format("   - [PREVENTABLE]    (Unexpired active returns):  %d units\n", wastePreventable));
        sb.append(String.format("   - [EXPIRED_UNUSED] (Expired unconsumed supply): %d units\n", wasteExpiredUnused));
        sb.append(String.format("   - [PREVENTABLE-REV](Missing expiry date):       %d units\n", wasteReview));
        sb.append("   -------------------------------------------------------------\n");
        sb.append(String.format("   Total Preventable Units:             %d units (%5.1f%% of volume)\n",
                totalPreventablePens, preventableRate));
        sb.append(String.format("   Estimated Cost of Preventable Waste: $%.2f\n", financialLoss));
        sb.append(String.format("   * Note: Financial loss calculation assumes $%.2f/pen based on config.txt COST_PER_PEN.\n\n", costPerPen));

        sb.append("================================================================================\n");
        sb.append("CLINICAL REGULATORY NOTICE:\n");
        sb.append("Returned insulin devices and medicinal products are NEVER reissued under\n");
        sb.append("any circumstances. All returns are securely routed to destruction or recycling.\n");
        sb.append("================================================================================\n");
        return sb.toString();
    }
}
