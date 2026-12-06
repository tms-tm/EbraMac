package penreturn;

import java.util.Locale;

/**
 * Monthly report (spec 5.8, M6). Voided records are left out of every total and only counted.
 * Costs are estimates in RM: priced pens x COST_PER_PEN, partial pens at full price.
 */
public class MonthlyReport extends Report {
    private final String month; // YYYY-MM
    private final ReturnRecord[] returns;
    private final int returnCount;
    private final IncidentRecord[] incidents;
    private final int incidentCount;
    private final PickupRecord[] pickups;
    private final int pickupCount;
    private final CollectionContainer[] containers;
    private final int containerCount;
    private final double costPerPen;
    private final boolean costIsDefault;

    public MonthlyReport(String reportId, String generatedDate, String branchId, String month,
                         ReturnRecord[] returns, int returnCount,
                         IncidentRecord[] incidents, int incidentCount,
                         PickupRecord[] pickups, int pickupCount,
                         CollectionContainer[] containers, int containerCount,
                         double costPerPen, boolean costIsDefault) {
        super(reportId, generatedDate, branchId);
        this.month = month;
        this.returns = returns;
        this.returnCount = returnCount;
        this.incidents = incidents;
        this.incidentCount = incidentCount;
        this.pickups = pickups;
        this.pickupCount = pickupCount;
        this.containers = containers;
        this.containerCount = containerCount;
        this.costPerPen = costPerPen;
        this.costIsDefault = costIsDefault;
    }

    public String getFileName() { return "monthly_" + month + ".txt"; }

    /** The 5.8 totals of a set of records; also used by the consolidation report. */
    static final class Totals {
        static final String[] CATEGORIES = {"UNAVOIDABLE", "PREVENTABLE", "EXPIRED_UNUSED", "PREVENTABLE (REVIEW)", "OTHER"};
        static final String[] REASONS = {"SIDE_EFFECTS", "DOSE_CHANGE", "EXPIRED", "NO_LONGER_NEEDED", "OTHER", "N/A"};

        int records, pens, looseNeedles, voided, counselled, aiUsed;
        final int[] categoryRecords = new int[CATEGORIES.length];
        final int[] categoryPens = new int[CATEGORIES.length];
        final int[] reasonRecords = new int[REASONS.length];
        final int[] reasonPens = new int[REASONS.length];
        int preventablePens, reviewPens, clinicianPens, unlistedPens;

        void add(ReturnRecord r) {
            if (r.isVoided()) { voided++; return; }
            records++;
            pens += r.getPenBodyCount();
            if (!r.isNeedleAttached()) looseNeedles += r.getNeedleCount();
            if (r.isCounselled()) counselled++;
            if (r.isAiUsed()) aiUsed++;
            int category = indexOf(CATEGORIES, r.getWastageCategory(), CATEGORIES.length - 1);
            categoryRecords[category]++;
            categoryPens[category] += r.getPenBodyCount();
            String reason = r.getReason();
            int why = indexOf(REASONS, reason, 4); // an unknown code counts as OTHER
            reasonRecords[why]++;
            reasonPens[why] += r.getPenBodyCount();
            boolean unexpired = category == 1;
            if (!unexpired && category != 3) return; // only PREVENTABLE and REVIEW pens are priced or listed
            if ("SIDE_EFFECTS".equals(reason) || "DOSE_CHANGE".equals(reason)) clinicianPens += r.getPenBodyCount();
            else if ("NO_LONGER_NEEDED".equals(reason) || "OTHER".equals(reason)) {
                if (unexpired) preventablePens += r.getPenBodyCount();
                else reviewPens += r.getPenBodyCount();
            } else unlistedPens += r.getPenBodyCount(); // e.g. EXPIRED with an unexpired date: not in the 5.8 table
        }

        /** Impact lines in IMPACT_LINES order. Every pen of the month is in exactly one, so they add up to pens. */
        int[] impactPens() {
            return new int[]{preventablePens, reviewPens, clinicianPens, unlistedPens,
                    categoryPens[2], categoryPens[0], categoryPens[4]};
        }

        private static int indexOf(String[] list, String value, int fallback) {
            for (int i = 0; i < list.length; i++) if (list[i].equals(value)) return i;
            return fallback;
        }

        void write(StringBuilder sb, double costPerPen) {
            sb.append("  Records: ").append(records).append('\n');
            sb.append("  Pens: ").append(pens).append('\n');
            sb.append("  Loose needles: ").append(looseNeedles).append('\n');
            sb.append("  Voided records (left out of all totals): ").append(voided).append('\n');
            sb.append("  Records with counselled=Y: ").append(counselled).append('\n');
            sb.append("  Records with aiUsed=Y: ").append(aiUsed).append('\n');
            sb.append(" By wastage category:\n");
            for (int i = 0; i < CATEGORIES.length; i++) {
                if (i == CATEGORIES.length - 1 && categoryRecords[i] == 0) continue;
                sb.append("  ").append(CATEGORIES[i]).append(": ").append(categoryRecords[i]).append(" records, ")
                        .append(categoryPens[i]).append(" pens\n");
            }
            sb.append(" By reason:\n");
            for (int i = 0; i < REASONS.length; i++) {
                sb.append("  ").append("N/A".equals(REASONS[i]) ? "N/A (needles only)" : REASONS[i]).append(": ")
                        .append(reasonRecords[i]).append(" records, ").append(reasonPens[i]).append(" pens\n");
            }
            sb.append(" Cost estimate (PREVENTABLE and REVIEW pens; partial pens at full price):\n");
            sb.append("  Preventable: ").append(preventablePens).append(" pens, ").append(rm(preventablePens * costPerPen)).append('\n');
            sb.append("  Needs review (unknown expiry): ").append(reviewPens).append(" pens, ").append(rm(reviewPens * costPerPen)).append('\n');
            sb.append("  Clinician-related (not priced): ").append(clinicianPens).append(" pens\n");
            if (unlistedPens > 0) sb.append("  Other reason codes (not priced): ").append(unlistedPens).append(" pens\n");
            sb.append("  Estimated total cost: ").append(rm((preventablePens + reviewPens) * costPerPen)).append(" (estimate)\n");
        }

        static String rm(double amount) { return String.format(Locale.ROOT, "RM %.2f", amount); }

        static String priceNote(double costPerPen, boolean costIsDefault) {
            return "Price per pen: " + rm(costPerPen) + (costIsDefault
                    ? " (WARNING: COST_PER_PEN in config.txt is missing or invalid; this default is used)"
                    : " (COST_PER_PEN in config.txt)") + "\n";
        }
    }

    /** Ids of the impact lines; only the first two are priced. */
    static final String[] IMPACT_LINES = {"PREVENTABLE", "NEEDS_REVIEW", "CLINICIAN", "OTHER_REASON", "EXPIRED_UNUSED", "USED_UP", "OTHER"};

    /** Impact figures for the manager page: pens per IMPACT_LINES entry, plus the month's pen total last. */
    int[] impact() {
        Totals t = totals();
        int[] lines = t.impactPens();
        int[] out = new int[lines.length + 1];
        int sum = 0;
        for (int i = 0; i < lines.length; i++) { out[i] = lines[i]; sum += lines[i]; }
        if (sum != t.pens) throw new IllegalStateException("Impact lines do not add up to the pen total.");
        out[lines.length] = t.pens;
        return out;
    }

    String getMonth() { return month; }
    double getCostPerPen() { return costPerPen; }
    boolean isCostDefault() { return costIsDefault; }

    private Totals totals() {
        Totals t = new Totals();
        for (int i = 0; i < returnCount; i++)
            if (returns[i] != null && returns[i].getDate().startsWith(month + "-")) t.add(returns[i]);
        return t;
    }

    private boolean isAttachedIncident(IncidentRecord inc) {
        return inc != null && "NEEDLE_ATTACHED".equals(inc.getType()) && inc.getDate().startsWith(month + "-")
                && inc.isCounted(returns, returnCount);
    }

    ReportSummary summaryInput() {
        ReportSummary s = new ReportSummary("Monthly summary", month, costPerPen);
        s.branch(branchId);
        totals().write(s.figures, costPerPen);
        int attached = 0;
        for (int i = 0; i < incidentCount; i++) if (isAttachedIncident(incidents[i])) attached++;
        s.figures.append("  Needle-attached incidents: ").append(attached).append('\n');
        return s;
    }

    @Override
    public String generate() {
        String prefix = month + "-";
        Totals t = totals();

        StringBuilder sb = new StringBuilder();
        sb.append("PENRETURN MONTHLY REPORT ").append(month).append('\n');
        sb.append("Branch: ").append(branchId).append("   Report: ").append(reportId).append("   Generated: ").append(generatedDate).append('\n');
        sb.append(Totals.priceNote(costPerPen, costIsDefault));
        sb.append("\nRETURNS\n");
        t.write(sb, costPerPen);

        StringBuilder list = new StringBuilder();
        int attached = 0;
        for (int i = 0; i < incidentCount; i++) {
            IncidentRecord inc = incidents[i];
            if (!isAttachedIncident(inc)) continue;
            attached++;
            list.append("  [").append(inc.getDate()).append("] ").append(inc.getSlipId()).append(" | ")
                    .append(inc.getStaffId()).append(" | ").append(inc.getNote()).append('\n');
        }
        sb.append("\nNEEDLE-ATTACHED INCIDENTS: ").append(attached).append('\n').append(list);

        list.setLength(0);
        int manifests = 0, items = 0;
        for (int i = 0; i < pickupCount; i++) {
            PickupRecord p = pickups[i];
            if (p == null || !p.getDate().startsWith(prefix)) continue;
            boolean seen = false;
            for (int j = 0; j < i; j++)
                if (pickups[j] != null && pickups[j].getDate().startsWith(prefix) && pickups[j].getManifestId().equalsIgnoreCase(p.getManifestId())) seen = true;
            if (!seen) manifests++;
            items += p.getItemCount();
            list.append("  [").append(p.getDate()).append("] ").append(p.getManifestId()).append(" | ").append(p.getContainerId())
                    .append(" | ").append(p.getType()).append(" | ").append(p.getContractor()).append(" | items: ").append(p.getItemCount()).append('\n');
        }
        sb.append("\nPICKUPS: ").append(manifests).append(" manifests, ").append(items).append(" items\n").append(list);

        sb.append("\nFILL LEVELS (as of report date ").append(generatedDate).append(")\n");
        for (int i = 0; i < containerCount; i++) {
            CollectionContainer c = containers[i];
            if (c == null || "COLLECTED".equalsIgnoreCase(c.getStatus())) continue;
            sb.append("  ").append(c.getContainerId()).append(" | ").append(c.getType()).append(" | ").append(c.getStatus())
                    .append(" | ").append(c.getCurrentCount()).append(" of ").append(c.getCapacity()).append('\n');
        }
        sb.append("\nReturned products are never reissued.\n");
        return sb.toString();
    }
}
