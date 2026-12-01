package penreturn;

/**
 * Main application entry point for the PenReturn Clinical Disposal & Stewardship System.
 * Starts the console interface.
 */
public class Main {
    public static void main(String[] args) {
        try {
            ConsoleUI ui = new ConsoleUI();
            ui.start();
        } catch (Exception e) {
            System.err.println("[FATAL SYSTEM ERROR] Unexpected runtime termination: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
