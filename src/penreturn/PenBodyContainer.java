package penreturn;

/**
 * Concrete container for de-needled pen device casings and bodies destined for polymer recycling.
 * Disposal stream is driven dynamically by configuration (PENBODY_STREAM) rather than hardcoded.
 */
public class PenBodyContainer extends CollectionContainer {
    private final String streamClassification;

    public PenBodyContainer(String containerId, int capacity, int currentCount, String status, String sealedDate, String streamClassification) {
        super(containerId, "PENBODY", capacity, currentCount, status, sealedDate);
        this.streamClassification = (streamClassification != null && !streamClassification.trim().isEmpty())
                ? streamClassification.trim() : "PHARMACEUTICAL_PLASTIC_RECYCLING";
    }

    public PenBodyContainer(String containerId, int capacity, int currentCount, String status, String sealedDate) {
        this(containerId, capacity, currentCount, status, sealedDate, "PHARMACEUTICAL_PLASTIC_RECYCLING");
    }

    public PenBodyContainer(String containerId, int capacity, int currentCount, String status) {
        this(containerId, capacity, currentCount, status, "-", "PHARMACEUTICAL_PLASTIC_RECYCLING");
    }

    @Override
    public String getPickupStream() {
        return streamClassification;
    }

    @Override
    public String manifestLabel() {
        return "De-Needled Pen Devices (" + streamClassification + ")";
    }
}
