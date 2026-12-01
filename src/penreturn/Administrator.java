package penreturn;

/**
 * Concrete Staff subclass representing the system administrator.
 * Overrides showMenu() to route to the Administrator system audit portal.
 */
public class Administrator extends Staff {

    public Administrator(String staffId, String name, String pin) {
        super(staffId, name, "ADMIN", pin);
    }

    @Override
    public void showMenu(ConsoleUI ui) {
        ui.runAdminMenu(this);
    }
}
