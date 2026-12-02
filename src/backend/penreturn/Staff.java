package penreturn;

/**
 * Abstract base class representing an authenticated pharmacy staff member.
 * Subclasses implement role-specific behavior and menu routing via polymorphic dispatch.
 * Contains ZERO System.out or Scanner dependencies (Logic/UI separation rule).
 */
public abstract class Staff {
    protected String staffId;
    protected String name;
    protected String role;
    protected String pin;
    protected String status; // "ACTIVE" or "INACTIVE", defaults to "ACTIVE"

    public Staff(String staffId, String name, String role, String pin) {
        this.staffId = staffId != null ? staffId.trim() : "";
        this.name = name != null ? name.trim() : "";
        this.role = role != null ? role.trim().toUpperCase() : "PHARMACIST";
        this.pin = pin != null ? pin.trim() : "";
        this.status = "ACTIVE";
    }

    /**
     * Polymorphic menu dispatch method called by the UI controller.
     *
     * @param ui Active ConsoleUI instance
     */
    public abstract void showMenu(ConsoleUI ui);

    /**
     * The actions this role may do, in menu order: the single list of permissions. PenReturnApp checks
     * can(action) before every restricted action and the screens build their menus from it.
     */
    public abstract String[] menuItems();

    public boolean can(String action) {
        String[] items = menuItems();
        for (int i = 0; i < items.length; i++) if (items[i].equals(action)) return true;
        return false;
    }

    public boolean verifyPin(String inputPin) {
        return this.pin != null && this.pin.equals(inputPin);
    }

    public String getStaffId() { return staffId; }
    public String getName() { return name; }
    public String getRole() { return role; }

    public boolean isActive() { return "ACTIVE".equals(status); }

    public String getStatus() { return status; }

    public void setStatus(String newStatus) {
        if (newStatus == null) { this.status = "ACTIVE"; return; }
        String s = newStatus.trim().toUpperCase();
        if (s.equals("ACTIVE") || s.equals("INACTIVE")) this.status = s;
        else throw new IllegalArgumentException("Invalid status: " + newStatus + "; must be ACTIVE or INACTIVE");
    }

    public String toPipeString() {
        return staffId + "|" + name + "|" + role + "|" + pin + "|" + status;
    }

    @Override
    public String toString() {
        return "[" + role + "] " + name + " (ID: " + staffId + ")";
    }
}
