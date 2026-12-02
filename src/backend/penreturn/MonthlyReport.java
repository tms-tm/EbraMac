package penreturn;

/**
 * Concrete report generating a monthly deterministic pharmacy reconciliation statement.
 * Calculates waste prevention rates, safety metrics, and financial loss estimates.
 *
 * Implements clinical audit requirements:
 * - Deterministic wastage breakdown (UNAVOIDABLE, PREVENTABLE, EXPIRED_UNUSED, REVIEW)
 * - Preventable wastage rate percentage
 * - Financial loss estimate based on COST_PER_PEN (explicitly labelled as an assumption)
 * - Non-reissue regulatory warning on footer.
 */
public class MonthlyReport extends Report {
    private final ReturnRecord[] returns;
    private final int returnCount;
    private final IncidentRecord[] incidents;
    private final int incidentCount;
    private final PickupRecord[] pickups;
    private final int pickupCount;
    private final double costPerPen;
    private final String targetMonth; // Format "YYYY-MM" or "ALL"

    public MonthlyReport(String reportId, String generatedDate, String branchId,
                         ReturnRecord[] returns, int returnCount,
                         IncidentRecord[] incidents, int incidentCount,
                         PickupRecord[] pickups, int pickupCount,
                         double costPerPen, String targetMonth) {
        super(reportId, generatedDate, branchId);
        this.returns = returns;
        this.returnCount = returnCount;
        this.incidents = incidents;
        this.incidentCount = incidentCount;
        this.pickups = pickups;
        this.pickupCount = pickupCount;
        this.costPerPen = costPerPen;
        this.targetMonth = (targetMonth != null && !targetMonth.trim().isEmpty()) ? targetMonth.trim() : "ALL";
    }

    @Override
    public String generate() {
        StringBuilder sb = new StringBuilder();
        sb.append("================================================================================\n");
        sb.append("                 PENRETURN MONTHLY CLINICAL RECONCILIATION REPORT               \n");
        sb.append("================================================================================\n");
        sb.append(String.format("Report Reference: %-30s Generated: %s\n", reportId, generatedDate));
        sb.append(String.format("Operating Branch: %-30s Filter Month: %s\n", branchId, targetMonth));
        sb.append("--------------------------------------------------------------------------------\n\n");

        int totalPens = 0;
        int totalNeedles = 0;
        int attachedBreaches = 0;
        int counselledCount = 0;
        int filteredReturnCount = 0;

        // Reason counters
        int reasonSideEffects = 0;
        int reasonDoseChange = 0;
        int reasonExpired = 0;
        int reasonNoLongerNeeded = 0;
        int reasonOther = 0;

        // Wastage counters
        int wasteUnavoidable = 0;
        int wastePreventable = 0;
        int wasteExpiredUnused = 0;
        int wasteReview = 0;

        for (int i = 0; i < returnCount; i++) {
            ReturnRecord r = returns[i];
            if (r == null || r.isVoided()) continue;
            if (!"ALL".equalsIgnoreCase(targetMonth) && !r.getDate().startsWith(targetMonth)) {
                continue;
            }

            filteredReturnCount++;
            totalPens += r.getPenBodyCount();
            totalNeedles += r.getNeedleCount();
            if (r.isNeedleAttached()) attachedBreaches++;
            if (r.isCounselled()) counselledCount++;

            // Reason tally
            String rsn = r.getReason();
            if ("SIDE_EFFECTS".equalsIgnoreCase(rsn)) reasonSideEffects++;
            else if ("DOSE_CHANGE".equalsIgnoreCase(rsn)) reasonDoseChange++;
            else if ("EXPIRED".equalsIgnoreCase(rsn)) reasonExpired++;
            else if ("NO_LONGER_NEEDED".equalsIgnoreCase(rsn)) reasonNoLongerNeeded++;
            else reasonOther++;

            // Wastage category tally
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

        int preventablePensTotal = wastePreventable + wasteReview;
        double preventableRate = totalPens > 0 ? ((double) preventablePensTotal / totalPens) * 100.0 : 0.0;
        double financialLoss = preventablePensTotal * costPerPen;

        sb.append("1. CLINICAL VOLUME & LOGISTICS SUMMARY:\n");
        sb.append(String.format("   Total Intake Transactions:            %d\n", filteredReturnCount));
        sb.append(String.format("   Total Pen Device Units Diverted:      %d\n", totalPens));
        sb.append(String.format("   Total Needles & Sharps Secured:       %d\n", totalNeedles));
        sb.append(String.format("   Needle-Attached Safety Incidents:     %d (Never-Refuse Policy Applied)\n", attachedBreaches));
        sb.append(String.format("   Documented Pharmacist Consultations:  %d\n\n", counselledCount));

        sb.append("2. PRIMARY RETURN REASONS BREAKDOWN:\n");
        sb.append(String.format("   - Adverse Drug Reactions / Side Effects:  %3d  (%5.1f%%)\n",
                reasonSideEffects, calcPercent(reasonSideEffects, filteredReturnCount)));
        sb.append(String.format("   - Prescribed Dose / Regimen Change:      %3d  (%5.1f%%)\n",
                reasonDoseChange, calcPercent(reasonDoseChange, filteredReturnCount)));
        sb.append(String.format("   - Medication Supply Expired at Home:     %3d  (%5.1f%%)\n",
                reasonExpired, calcPercent(reasonExpired, filteredReturnCount)));
        sb.append(String.format("   - Therapy Concluded / No Longer Needed:  %3d  (%5.1f%%)\n",
                reasonNoLongerNeeded, calcPercent(reasonNoLongerNeeded, filteredReturnCount)));
        sb.append(String.format("   - Other Non-Standard Return Reasons:     %3d  (%5.1f%%)\n\n",
                reasonOther, calcPercent(reasonOther, filteredReturnCount)));

        sb.append("3. PHARMACEUTICAL WASTAGE CLASSIFICATION MATRIX:\n");
        sb.append(String.format("   [UNAVOIDABLE]    (Empty finished devices):       %3d pens\n", wasteUnavoidable));
        sb.append(String.format("   [PREVENTABLE]    (Unexpired partial/unopened):   %3d pens\n", wastePreventable));
        sb.append(String.format("   [EXPIRED_UNUSED] (Expired unconsumed supply):    %3d pens\n", wasteExpiredUnused));
        sb.append(String.format("   [PREVENTABLE-REV](Missing expiry date audited):  %3d pens\n", wasteReview));
        sb.append(String.format("   -------------------------------------------------------------\n"));
        sb.append(String.format("   Total Preventable Pens (Active + Review):        %3d pens\n", preventablePensTotal));
        sb.append(String.format("   Preventable Wastage Rate:                       %5.1f%%\n", preventableRate));
        sb.append(String.format("   Estimated Cost of Preventable Waste:            $%.2f\n", financialLoss));
        sb.append(String.format("   * Note: Financial loss calculation assumes $%.2f/pen based on config.txt COST_PER_PEN.\n\n", costPerPen));

        // Incidents summary
        sb.append("4. SAFETY BREACHES & NEEDLE-ATTACHED INCIDENTS:\n");
        int monthlyIncidents = 0;
        for (int i = 0; i < incidentCount; i++) {
            IncidentRecord inc = incidents[i];
            if (inc == null || !inc.isCounted(returns, returnCount)) continue;
            if ("ALL".equalsIgnoreCase(targetMonth) || inc.getDate().startsWith(targetMonth)) {
                monthlyIncidents++;
                sb.append(String.format("   - [%s] %s | Slip: %s | Staff: %s | %s\n",
                        inc.getDate(), inc.getType(), inc.getSlipId(), inc.getStaffId(), inc.getNote()));
            }
        }
        if (monthlyIncidents == 0) {
            sb.append("   (Zero safety incidents recorded for this reporting period)\n");
        }
        sb.append("\n");

        // Contractor pickups summary
        sb.append("5. CONTRACTOR WASTE CONSIGNMENT & PICKUPS:\n");
        int monthlyPickups = 0;
        for (int i = 0; i < pickupCount; i++) {
            PickupRecord p = pickups[i];
            if (p == null) continue;
            if ("ALL".equalsIgnoreCase(targetMonth) || p.getDate().startsWith(targetMonth)) {
                monthlyPickups++;
                sb.append(String.format("   - [%s] Manifest: %-14s | Container: %-12s [%-7s] | Contractor: %-22s | Items: %d\n",
                        p.getDate(), p.getManifestId(), p.getContainerId(), p.getType(), p.getContractor(), p.getItemCount()));
            }
        }
        if (monthlyPickups == 0) {
            sb.append("   (Zero contractor consignments recorded for this reporting period)\n");
        }

        sb.append("\n================================================================================\n");
        sb.append("CLINICAL REGULATORY NOTICE:\n");
        sb.append("Returned insulin devices and medicinal products are NEVER reissued under\n");
        sb.append("any circumstances. All returns are securely routed to destruction or recycling.\n");
        sb.append("================================================================================\n");
        return sb.toString();
    }

    private double calcPercent(int count, int total) {
        if (total <= 0) return 0.0;
        return ((double) count / total) * 100.0;
    }
}
