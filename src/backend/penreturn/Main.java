package penreturn;

/**
 * Main application entry point for the PenReturn Clinical Disposal & Stewardship System.
 * Dispatches to ConsoleUI or GuiUI based on UI_MODE in config.txt (or --gui / --console).
 */
public class Main {
    public static void main(String[] args) {
        try {
            String mode = "CONSOLE";
            try {
                FileManager fm = new FileManager();
                mode = fm.getConfig("UI_MODE", "CONSOLE");
            } catch (Exception ignored) { }
            // Command-line override: java -cp bin penreturn.Main --gui | --console
            for (int i = 0; i < args.length; i++) {
                if ("--gui".equalsIgnoreCase(args[i])) mode = "GUI";
                if ("--console".equalsIgnoreCase(args[i])) mode = "CONSOLE";
            }
            if ("GUI".equalsIgnoreCase(mode)) {
                GuiUI ui = new GuiUI();
                ui.start();
            } else {
                ConsoleUI ui = new ConsoleUI();
                ui.start();
            }
        } catch (Exception e) {
            System.err.println("[FATAL SYSTEM ERROR] Unexpected runtime termination: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
