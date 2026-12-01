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

    public Staff(String staffId, String name, String role, String pin) {
        this.staffId = staffId != null ? staffId.trim() : "";
        this.name = name != null ? name.trim() : "";
        this.role = role != null ? role.trim().toUpperCase() : "PHARMACIST";
        this.pin = pin != null ? pin.trim() : "";
    }

    /**
     * Polymorphic menu dispatch method called by the UI controller.
     *
     * @param ui Active ConsoleUI instance
     */
    public abstract void showMenu(ConsoleUI ui);

    public boolean verifyPin(String inputPin) {
        return this.pin != null && this.pin.equals(inputPin);
    }

    public String getStaffId() { return staffId; }
    public String getName() { return name; }
    public String getRole() { return role; }
    public String getPin() { return pin; }

    public String toPipeString() {
        return staffId + "|" + name + "|" + role + "|" + pin;
    }

    @Override
    public String toString() {
        return "[" + role + "] " + name + " (ID: " + staffId + ")";
    }
}
