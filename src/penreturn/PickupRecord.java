package penreturn;

/**
 * Record representing a hazardous or recycling waste collection event by a licensed contractor.
 * Persisted format: manifestId|containerId|type|date|contractor|staffId|itemCount
 */
public class PickupRecord {
    private final String manifestId;
    private final String containerId;
    private final String type;
    private final String date;
    private final String contractor;
    private final String staffId;
    private final int itemCount;

    public PickupRecord(String manifestId, String containerId, String type, String date,
                        String contractor, String staffId, int itemCount) {
        this.manifestId = manifestId != null ? manifestId.trim() : "";
        this.containerId = containerId != null ? containerId.trim() : "";
        this.type = type != null ? type.trim().toUpperCase() : "SHARPS";
        this.date = date != null ? date.trim() : "";
        this.contractor = contractor != null ? contractor.trim().replace('|', '/') : "";
        this.staffId = staffId != null ? staffId.trim() : "";
        this.itemCount = itemCount;
    }

    public String getManifestId() { return manifestId; }
    public String getContainerId() { return containerId; }
    public String getType() { return type; }
    public String getDate() { return date; }
    public String getContractor() { return contractor; }
    public String getStaffId() { return staffId; }
    public int getItemCount() { return itemCount; }

    /**
     * Serializes this record into pipe-delimited format:
     * manifestId|containerId|type|date|contractor|staffId|itemCount
     */
    public String toPipeString() {
        return manifestId + "|" +
               containerId + "|" +
               type + "|" +
               date + "|" +
               contractor + "|" +
               staffId + "|" +
               itemCount;
    }

    @Override
    public String toString() {
        return "Manifest: " + manifestId + " | Container: " + containerId +
               " [" + type + "] | Date: " + date + " | Contractor: " + contractor +
               " | Items: " + itemCount;
    }
}
