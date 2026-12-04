package penreturn;

import javax.swing.JOptionPane;
import java.io.IOException;

/**
 * Main application entry point for the PenReturn Clinical Disposal & Stewardship System.
 * FRONTEND=WEB|CONSOLE in config.txt chooses the web server or the console; --web, --console and
 * --gui (the Swing staff window) override it.
 */
public class Main {
    public static void main(String[] args) {
        try {
            FileManager fm = new FileManager();
            String mode = chooseFrontend(args, fm);
            boolean gui = "GUI".equals(mode);
            // before anything can write: only one running copy
            try {
                AppLock.acquire(fm.getDataDir(), gui ? Main::askDialog : AppLock::askConsole);
            } catch (IOException e) {
                System.err.println(e.getMessage());
                if (gui && !java.awt.GraphicsEnvironment.isHeadless())
                    JOptionPane.showMessageDialog(null, e.getMessage(), "PenReturn", JOptionPane.ERROR_MESSAGE);
                System.exit(1);
            }
            if (gui) {
                new GuiUI().start();
            } else if ("CONSOLE".equals(mode)) {
                new ConsoleUI(new PenReturnApp(fm)).start();
            } else {
                try {
                    PatientServer.serve(new PenReturnApp(fm));
                } catch (IOException e) { // e.g. the port is in use: the message says what to do
                    System.err.println(e.getMessage());
                    System.exit(1);
                }
            }
        } catch (Exception e) {
            System.err.println("[FATAL SYSTEM ERROR] Unexpected runtime termination: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }

    /** "WEB", "CONSOLE" or "GUI". UI_MODE only affects console drawing and is not read here. */
    static String chooseFrontend(String[] args, FileManager fm) {
        String old = fm.getConfig("UI_MODE", "").trim();
        if (fm.getConfig("FRONTEND", null) == null && (old.equalsIgnoreCase("GUI") || old.equalsIgnoreCase("CONSOLE")))
            fm.addWarning("UI_MODE=" + old + " no longer picks the frontend; set FRONTEND=WEB or CONSOLE in config.txt.");
        for (int i = args.length - 1; i >= 0; i--) {
            if ("--gui".equalsIgnoreCase(args[i])) return "GUI";
            if ("--console".equalsIgnoreCase(args[i])) return "CONSOLE";
            if ("--web".equalsIgnoreCase(args[i])) return "WEB";
        }
        String f = fm.getConfig("FRONTEND", "WEB").trim().toUpperCase();
        if (f.equals("CONSOLE") || f.equals("WEB")) return f;
        fm.addWarning("FRONTEND must be WEB or CONSOLE (got \"" + f + "\"); using WEB.");
        return "WEB";
    }

    private static boolean askDialog(String path) {
        if (java.awt.GraphicsEnvironment.isHeadless()) return false;
        return JOptionPane.showConfirmDialog(null, "PenReturn did not close properly last time and left the lock file\n" + path
                + "\n\nClear it and start? Choose Yes only if no other copy is running.", "PenReturn",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }
}
