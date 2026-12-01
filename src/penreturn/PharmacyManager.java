package penreturn;

/**
 * Concrete Staff subclass representing the pharmacy manager.
 * Overrides showMenu() to route to the Pharmacy Manager logistics portal.
 */
public class PharmacyManager extends Staff {

    public PharmacyManager(String staffId, String name, String pin) {
        super(staffId, name, "MANAGER", pin);
    }

    @Override
    public void showMenu(ConsoleUI ui) {
        ui.runManagerMenu(this);
    }
}
