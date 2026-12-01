package penreturn;

/**
 * Concrete container for hazardous clinical sharps and attached needle units.
 * Overrides getPickupStream() and manifestLabel() to represent the rigid biohazard stream.
 */
public class SharpsContainer extends CollectionContainer {

    public SharpsContainer(String containerId, int capacity, int currentCount, String status, String sealedDate) {
        super(containerId, "SHARPS", capacity, currentCount, status, sealedDate);
    }

    public SharpsContainer(String containerId, int capacity, int currentCount, String status) {
        super(containerId, "SHARPS", capacity, currentCount, status, "-");
    }

    @Override
    public String getPickupStream() {
        return "CLINICAL_SHARPS_BIOHAZARD";
    }

    @Override
    public String manifestLabel() {
        return "Clinical Biohazard Sharps (Rigid Puncture-Resistant Stream)";
    }
}
