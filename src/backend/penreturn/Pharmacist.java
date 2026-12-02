package penreturn;

/**
 * Concrete Staff subclass representing a clinical pharmacist.
 * Overrides showMenu() to route to the Pharmacist TUI portal.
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

    @Override
    public void showMenu(ConsoleUI ui) {
        ui.runPharmacistMenu(this);
    }
}
