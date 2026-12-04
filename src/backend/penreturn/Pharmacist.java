package penreturn;

/**
 * Concrete Staff subclass representing a clinical pharmacist.
 * Overrides menuItems() with the pharmacist permissions.
 */
public class Pharmacist extends Staff {

    public Pharmacist(String staffId, String name, String pin) {
        super(staffId, name, "PHARMACIST", pin);
    }

    public Pharmacist(String staffId, String name, String pin, String status) {
        super(staffId, name, "PHARMACIST", pin);
        setStatus(status);
    }

    private static final String[] ITEMS = {"complete", "cancel", "walkin", "counselling", "void", "search", "containers", "seal"};

    @Override
    public String[] menuItems() { return ITEMS.clone(); }
}
