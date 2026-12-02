package penreturn;

/**
 * Concrete report generating a hazardous or recycled consignment transport manifest for licensed waste couriers.
 * One manifest covers every container of one pickup (all of one type).
 */
public class ManifestReport extends Report {
    private final PickupRecord[] lines;
    private final CollectionContainer[] bins;

    /** lines: the pickup's records (at least one); bins: the matching containers, an entry may be null. */
    public ManifestReport(String reportId, String branchId, PickupRecord[] lines, CollectionContainer[] bins) {
        super(reportId, lines[0].getDate(), branchId);
        this.lines = lines;
        this.bins = bins;
    }

    public String getManifestId() { return lines[0].getManifestId(); }

    public int getTotal() { return total(lines); }

    private static int total(PickupRecord[] lines) {
        int n = 0;
        for (int i = 0; i < lines.length; i++) n += lines[i].getItemCount();
        return n;
    }

    /** One line for a history list. */
    public static String summary(PickupRecord[] lines) {
        return lines[0].getManifestId() + " | " + lines[0].getDate() + " | " + lines[0].getType() + " | "
                + lines[0].getContractor() + " | containers: " + lines.length + " | items: " + total(lines);
    }

    @Override
    public String generate() {
        StringBuilder sb = new StringBuilder();
        sb.append("================================================================================\n");
        sb.append("             HAZARDOUS & RECYCLABLE WASTE CONSIGNMENT MANIFEST                  \n");
        sb.append("================================================================================\n");
        sb.append(String.format("Manifest ID:       %-30s\n", getManifestId()));
        sb.append(String.format("Dispatch Date:     %-30s\n", generatedDate));
        sb.append(String.format("Origin Branch:     %-30s\n", branchId));
        sb.append(String.format("Authorized Staff:  %-30s\n", lines[0].getStaffId()));
        sb.append(String.format("Contractor:        %-30s\n", lines[0].getContractor()));
        sb.append("--------------------------------------------------------------------------------\n");
        sb.append("CONSIGNMENT CONTAINER DETAILS:\n");
        sb.append(String.format("  Classification Type:    %s\n", lines[0].getType()));
        for (int i = 0; i < bins.length; i++) {
            if (bins[i] == null) continue;
            sb.append(String.format("  Logistics Waste Stream: %s\n", bins[i].getPickupStream()));
            sb.append(String.format("  Manifest Regulatory Tag:%s\n", bins[i].manifestLabel()));
            break;
        }
        for (int i = 0; i < lines.length; i++) {
            sb.append(String.format("  Container %-14s Items: %-6d Sealed: %s\n", lines[i].getContainerId(),
                    lines[i].getItemCount(), bins[i] == null ? "-" : bins[i].getSealedDate()));
        }
        sb.append(String.format("  Containers: %d    Total Consigned Units: %d\n", lines.length, getTotal()));
        sb.append("--------------------------------------------------------------------------------\n");
        sb.append("CHAIN OF CUSTODY CERTIFICATION:\n");
        sb.append("I hereby certify that the contents of this consignment have been securely\n");
        sb.append("sealed, checked for exterior biological or chemical contamination, and\n");
        sb.append("packaged in full accordance with national healthcare waste regulations.\n\n");
        sb.append("Pharmacy Custodian Signature: _______________________ Date: _______________\n\n");
        sb.append("Contractor Courier Signature: _______________________ Date: _______________\n");
        sb.append("================================================================================\n");
        sb.append("REGULATORY NOTICE: Returned insulin devices and clinical waste are never reissued.\n");
        sb.append("================================================================================\n");
        return sb.toString();
    }
}
