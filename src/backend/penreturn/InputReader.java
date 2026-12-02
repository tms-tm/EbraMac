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
            if (!scanner.hasNextLine()) {
                System.out.println("\n[SYSTEM] End of input detected. Exiting PenReturn...");
                System.exit(0);
            }
            return scanner.nextLine().trim();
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
            java.io.Console con = System.console(); // no echo when there is a real console
            char[] pw = con == null ? null : con.readPassword("%s", prompt);
            String input = con == null ? readLine(prompt) : (pw == null ? "" : new String(pw).trim());
            if (!input.isEmpty()) {
                return input;
            }
            renderer.printError("PIN cannot be empty. Please enter your security PIN.");
        }
    }
}
