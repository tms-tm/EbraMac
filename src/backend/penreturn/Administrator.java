package penreturn;

/**
 * Concrete Staff subclass representing the system administrator.
 * Overrides menuItems() with the administrator permissions.
 */
public class Administrator extends Staff {

    public Administrator(String staffId, String name, String pin) {
        super(staffId, name, "ADMIN", pin);
    }

    public Administrator(String staffId, String name, String pin, String status) {
        super(staffId, name, "ADMIN", pin);
        setStatus(status);
    }

    private static final String[] ITEMS = {"kpi", "staff", "ailog", "integrity", "config"};

    @Override
    public String[] menuItems() { return ITEMS.clone(); }
}
