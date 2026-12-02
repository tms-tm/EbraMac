package penreturn;

/**
 * Abstract base class representing a secure waste or recycling collection container.
 * Subclasses specialize according to the clinical or recycling waste stream.
 * Format in persistence: containerId|type(SHARPS/PENBODY)|capacity|currentCount|status|sealedDate
 */
public abstract class CollectionContainer {
    protected String containerId;
    protected String type; // "SHARPS" or "PENBODY"
    protected int capacity;
    protected int currentCount;
    protected String status; // "ACTIVE", "SEALED", "COLLECTED"
    protected String sealedDate; // "YYYY-MM-DD" or "-"

    /**
     * Constructs a CollectionContainer with full persistence attributes.
     *
     * @param containerId  Unique container identifier
     * @param type         Category type (SHARPS or PENBODY)
     * @param capacity     Maximum safe unit capacity
     * @param currentCount Current number of items deposited
     * @param status       Operational status (ACTIVE, SEALED, COLLECTED)
     * @param sealedDate   Date container was sealed, or "-" if active/unsealed
     */
    public CollectionContainer(String containerId, String type, int capacity, int currentCount, String status, String sealedDate) {
        this.containerId = containerId != null ? containerId.trim() : "";
        this.type = type != null ? type.trim().toUpperCase() : "PENBODY";
        this.capacity = capacity;
        this.currentCount = currentCount;
        this.status = status != null ? status.trim().toUpperCase() : "ACTIVE";
        this.sealedDate = (sealedDate != null && !sealedDate.trim().isEmpty()) ? sealedDate.trim() : "-";
    }

    /**
     * Backward-compatible constructor defaulting sealedDate to "-".
     */
    public CollectionContainer(String containerId, String type, int capacity, int currentCount, String status) {
        this(containerId, type, capacity, currentCount, status, "-");
    }

    /**
     * Returns the regulatory or logistics pickup stream designation.
     * Overridden by specialized container subclasses (polymorphism).
     *
     * @return Stream classification name
     */
    public abstract String getPickupStream();

    /**
     * Returns the human-readable manifest label for waste transport consignment documents.
     * Overridden by specialized container subclasses (polymorphism).
     *
     * @return Consignment manifest description
     */
    public abstract String manifestLabel();

    /**
     * Checks if this container can accept the given number of items.
     *
     * @param count Number of items to deposit
     * @return true if container is ACTIVE and has sufficient capacity
     */
    public boolean canAccept(int count) {
        return "ACTIVE".equalsIgnoreCase(this.status) && (this.currentCount + count <= this.capacity);
    }

    /**
     * Deposits items into the container.
     *
     * @param count Number of items to add
     * @throws ContainerFullException if container is not ACTIVE or capacity would be exceeded
     */
    public void addItem(int count) throws ContainerFullException {
        if (!"ACTIVE".equalsIgnoreCase(this.status)) {
            throw new ContainerFullException(containerId, capacity, currentCount);
        }
        if (this.currentCount + count > this.capacity) {
            throw new ContainerFullException(containerId, capacity, currentCount);
        }
        this.currentCount += count;
    }

    /**
     * Seals the container ready for collection contractor pickup.
     *
     * @param date Date of sealing (YYYY-MM-DD)
     */
    public void seal(String date) {
        this.status = "SEALED";
        this.sealedDate = (date != null && !date.trim().isEmpty()) ? date.trim() : "-";
    }

    /**
     * Seals the container with default date.
     */
    public void seal() {
        seal("-");
    }

    /**
     * Marks the container as collected by the contractor.
     */
    public void markCollected() {
        this.status = "COLLECTED";
    }

    public String getContainerId() {
        return containerId;
    }

    public String getType() {
        return type;
    }

    public int getCapacity() {
        return capacity;
    }

    public int getCurrentCount() {
        return currentCount;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getSealedDate() {
        return sealedDate;
    }

    public void setSealedDate(String sealedDate) {
        this.sealedDate = sealedDate;
    }

    public double getFillPercentage() {
        if (capacity <= 0) return 0.0;
        return ((double) currentCount / capacity) * 100.0;
    }

    /** Fill warning (spec P1): OK below 80%, NEARLY_FULL from 80%, FULL at 100%. */
    public String getWarning() {
        double pct = getFillPercentage();
        return pct >= 100 ? "FULL" : pct >= 80 ? "NEARLY_FULL" : "OK";
    }

    /**
     * Serializes this container into a pipe-delimited string.
     * Format: containerId|type|capacity|currentCount|status|sealedDate
     *
     * @return Pipe-delimited string
     */
    public String toPipeString() {
        return containerId + "|" + type + "|" + capacity + "|" + currentCount + "|" + status + "|" + sealedDate;
    }

    @Override
    public String toString() {
        return "[" + type + "] ID: " + containerId + " | Cap: " + currentCount + "/" + capacity +
                " (" + String.format("%.1f%%", getFillPercentage()) + ") | Status: " + status + " | Sealed: " + sealedDate;
    }
}
