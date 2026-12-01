package penreturn;

/**
 * Concrete report generating a hazardous or recycled consignment transport manifest for licensed waste couriers.
 */
public class ManifestReport extends Report {
    private final String manifestId;
    private final CollectionContainer container;
    private final String contractor;
    private final String staffId;

    public ManifestReport(String reportId, String generatedDate, String branchId,
                          String manifestId, CollectionContainer container,
                          String contractor, String staffId) {
        super(reportId, generatedDate, branchId);
        this.manifestId = manifestId;
        this.container = container;
        this.contractor = contractor;
        this.staffId = staffId;
    }

    @Override
    public String generate() {
        StringBuilder sb = new StringBuilder();
        sb.append("================================================================================\n");
        sb.append("             HAZARDOUS & RECYCLABLE WASTE CONSIGNMENT MANIFEST                  \n");
        sb.append("================================================================================\n");
        sb.append(String.format("Manifest ID:       %-30s\n", manifestId));
        sb.append(String.format("Dispatch Date:     %-30s\n", generatedDate));
        sb.append(String.format("Origin Branch:     %-30s\n", branchId));
        sb.append(String.format("Authorized Staff:  %-30s\n", staffId));
        sb.append(String.format("Carrier / Trans:   %-30s\n", contractor));
        sb.append("--------------------------------------------------------------------------------\n");
        sb.append("CONSIGNMENT CONTAINER DETAILS:\n");
        sb.append(String.format("  Container Identifier:   %s\n", container.getContainerId()));
        sb.append(String.format("  Classification Type:    %s\n", container.getType()));
        sb.append(String.format("  Logistics Waste Stream: %s\n", container.getPickupStream()));
        sb.append(String.format("  Manifest Regulatory Tag:%s\n", container.manifestLabel()));
        sb.append(String.format("  Total Consigned Units:  %d (Container Capacity: %d)\n",
                container.getCurrentCount(), container.getCapacity()));
        sb.append(String.format("  Container Sealed Date:  %s\n", container.getSealedDate()));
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
