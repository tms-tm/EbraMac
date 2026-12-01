package penreturn;

/**
 * Concrete Staff subclass representing a clinical pharmacist.
 * Overrides showMenu() to route to the Pharmacist TUI portal.
 */
public class Pharmacist extends Staff {

    public Pharmacist(String staffId, String name, String pin) {
        super(staffId, name, "PHARMACIST", pin);
    }

    @Override
    public void showMenu(ConsoleUI ui) {
        ui.runPharmacistMenu(this);
    }
}
