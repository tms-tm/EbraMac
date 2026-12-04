package penreturn;

import java.time.LocalDate;
import java.util.NoSuchElementException;
import java.util.Scanner;

/**
 * Robust console input reader.
 * Uses ONLY nextLine() and manual try/catch parsing to completely prevent
 * leftover-newline anomalies, scanner lockups, and unhandled NoSuchElementExceptions.
 */
public class InputReader {
    private final Scanner scanner;
    private final TuiRenderer renderer;

    /** Thrown out of any prompt when a logged-in screen sat idle. An Error, so no screen's catch (RuntimeException) swallows it. */
    static final class SessionExpired extends Error {
        private static final long serialVersionUID = 1L;
    }

    private java.util.function.LongSupplier idleClock; // null while nobody is logged in
    private final java.util.Timer alarm = new java.util.Timer(true);

    /** Starts the 5-minute idle logout (spec 4.3). */
    void startSession(java.util.function.LongSupplier clock) { idleClock = clock; }

    void endSession() { idleClock = null; }

    /** Waits for one answer. After 5 idle minutes the screen is cleared at once, and the late answer is thrown away. */
    private String timed(java.util.function.Supplier<String> input) {
        if (idleClock == null) return input.get();
        long asked = idleClock.getAsLong();
        java.util.TimerTask wipe = new java.util.TimerTask() {
            @Override
            public void run() {
                // shortcut: pushes the screen out of view but not out of the scrollback; a terminal library would be needed for that
                renderer.clearScreen();
                System.out.println("Logged out after 5 minutes idle. Press Enter to continue.");
            }
        };
        alarm.schedule(wipe, StaffApi.IDLE_MILLIS);
        String answer;
        try { answer = input.get(); }
        finally { wipe.cancel(); }
        if (idleClock.getAsLong() - asked >= StaffApi.IDLE_MILLIS) throw new SessionExpired();
        return answer;
    }

    private static void endOfInput() {
        System.out.println("\n[SYSTEM] End of input detected. Exiting PenReturn...");
        System.exit(0);
    }

    /** The console when it is a real terminal (so a PIN can be hidden), else null. Java 22+ returns a console for piped input too. */
    private static java.io.Console terminal() {
        java.io.Console con = System.console();
        if (con == null) return null;
        try { return (Boolean) java.io.Console.class.getMethod("isTerminal").invoke(con) ? con : null; }
        catch (ReflectiveOperationException e) { return con; } // before Java 22 a console is always a terminal
    }

    public InputReader(Scanner scanner, TuiRenderer renderer) {
        this.scanner = scanner;
        this.renderer = renderer;
    }

    /**
     * Reads a line safely, handling EOF gracefully.
     */
    public String readLine(String prompt) {
        if (prompt != null && !prompt.isEmpty()) {
            System.out.print(prompt);
        }
        try {
            return timed(() -> {
                if (!scanner.hasNextLine()) endOfInput();
                return scanner.nextLine().trim();
            });
        } catch (NoSuchElementException e) {
            System.out.println("\n[SYSTEM] Session terminated.");
            System.exit(0);
            return "";
        }
    }

    /**
     * Reads an integer within a bounded range [min, max].
     */
    public int readInt(String prompt, int min, int max) {
        while (true) {
            String input = readLine(prompt);
            try {
                int val = Integer.parseInt(input);
                if (val >= min && val <= max) {
                    return val;
                }
                renderer.printError(String.format("Value out of range. Please enter an integer between %d and %d.", min, max));
            } catch (NumberFormatException e) {
                renderer.printError("Invalid numeric input. Please enter a valid number.");
            }
        }
    }

    /**
     * Reads a choice from a list of allowed string options (case-insensitive).
     */
    public String readChoice(String prompt, String[] allowedOptions) {
        while (true) {
            String input = readLine(prompt).toUpperCase();
            for (int i = 0; i < allowedOptions.length; i++) {
                if (allowedOptions[i].equalsIgnoreCase(input)) {
                    return allowedOptions[i];
                }
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < allowedOptions.length; i++) {
                if (i > 0) sb.append(", ");
                sb.append(allowedOptions[i]);
            }
            renderer.printError("Invalid option. Allowed choices are: [" + sb.toString() + "]");
        }
    }

    /**
     * Reads a Yes/No boolean confirmation (accepts Y, y, YES, N, n, NO).
     */
    public boolean readYesNo(String prompt) {
        while (true) {
            String input = readLine(prompt).toUpperCase();
            if (input.equals("Y") || input.equals("YES")) {
                return true;
            }
            if (input.equals("N") || input.equals("NO")) {
                return false;
            }
            renderer.printError("Please enter 'Y' for Yes or 'N' for No.");
        }
    }

    /**
     * Reads a non-empty string up to maxLength.
     */
    public String readNonEmpty(String prompt, int maxLength) {
        while (true) {
            String input = readLine(prompt);
            if (input.isEmpty()) {
                renderer.printError("Input cannot be empty. Please enter a value.");
                continue;
            }
            if (input.length() > maxLength) {
                renderer.printError("Input exceeds maximum length of " + maxLength + " characters.");
                continue;
            }
            return input;
        }
    }

    /**
     * Reads an optional string, sanitizing pipes to slashes.
     */
    public String readOptional(String prompt, int maxLength) {
        String input = readLine(prompt);
        if (input.length() > maxLength) {
            input = input.substring(0, maxLength);
        }
        return ClinicalValidator.sanitizePipe(input);
    }

    /**
     * Reads a date in format YYYY-MM-DD, or defaults to current date if blank.
     */
    public String readDate(String prompt) {
        String defaultDate = LocalDate.now().toString();
        while (true) {
            String input = readLine(prompt + " [Default: " + defaultDate + "]: ");
            if (input.isEmpty()) {
                return defaultDate;
            }
            // Basic YYYY-MM-DD verification
            if (input.length() == 10 && input.charAt(4) == '-' && input.charAt(7) == '-') {
                return input;
            }
            renderer.printError("Invalid date format. Please use YYYY-MM-DD (e.g. 2026-11-20) or press Enter for today.");
        }
    }

    /**
     * Reads a security PIN without crashing on empty inputs.
     */
    public String readPin(String prompt) {
        while (true) {
            java.io.Console con = terminal(); // no echo when there is a real console
            String input = con == null ? readLine(prompt) : timed(() -> {
                char[] pw = con.readPassword("%s", prompt);
                if (pw == null) endOfInput();
                return new String(pw).trim();
            });
            if (!input.isEmpty()) {
                return input;
            }
            renderer.printError("PIN cannot be empty. Please enter your security PIN.");
        }
    }
}
