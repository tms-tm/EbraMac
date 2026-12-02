package penreturn;

/**
 * Concrete Staff subclass representing the pharmacy manager.
 * Overrides showMenu() to route to the Pharmacy Manager logistics portal.
 */
public class PharmacyManager extends Staff {

    public PharmacyManager(String staffId, String name, String pin) {
        super(staffId, name, "MANAGER", pin);
    }

    public PharmacyManager(String staffId, String name, String pin, String status) {
        super(staffId, name, "MANAGER", pin);
        setStatus(status);
    }

    private static final String[] ITEMS = {"containers", "seal", "pickup", "history", "search", "report", "export"};

    @Override
    public String[] menuItems() { return ITEMS.clone(); }

    @Override
    public void showMenu(ConsoleUI ui) {
        ui.runManagerMenu(this);
    }
}
