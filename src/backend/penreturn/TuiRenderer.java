package penreturn;

import java.io.PrintStream;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

/**
 * Terminal UI rendering engine supporting both UNICODE and ASCII box-drawing modes,
 * customizable ANSI color styles (behind USE_COLOR config), fixed-width aligned layout panels,
 * and visual progress meters for waste container capacities.
 */
public class TuiRenderer {
    private final boolean unicodeMode;
    private final boolean useColor;
    private final int width = 78;

    // ANSI Escape Color Codes
    private static final String RESET = "\u001B[0m";
    private static final String BOLD = "\u001B[1m";
    private static final String RED = "\u001B[31m";
    private static final String GREEN = "\u001B[32m";
    private static final String YELLOW = "\u001B[33m";
    private static final String BLUE = "\u001B[34m";
    private static final String CYAN = "\u001B[36m";

    public TuiRenderer(String uiMode, boolean useColor) {
        this.unicodeMode = !"ASCII".equalsIgnoreCase(uiMode); // old values such as GUI or CONSOLE draw as UNICODE
        this.useColor = useColor;

        if (unicodeMode) {
            try {
                System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8.name()));
            } catch (UnsupportedEncodingException ignored) {}
        }
    }

    public boolean isUnicodeMode() { return unicodeMode; }
    public boolean isUseColor() { return useColor; }

    public void clearScreen() {
        for (int i = 0; i < 30; i++) {
            System.out.println();
        }
    }

    public String color(String text, String ansiCode) {
        if (!useColor) return text;
        return ansiCode + text + RESET;
    }

    public void renderHeader(String branchId, String staffName, String role) {
        String title = "PenReturn: Clinical Device Stewardship System";
        String context = "Branch: " + (branchId != null ? branchId : "B101") +
                (staffName != null ? " | Staff: " + staffName + " (" + role + ")" : " | Public Terminal");

        printBoxTop();
        printBoxLine(centerText(title, width - 4), true);
        printBoxLine(centerText(context, width - 4), false);
        printBoxBottom();
    }

    public void renderPanel(String title, String[] lines) {
        printBoxTop();
        if (title != null && !title.isEmpty()) {
            printBoxLine(" " + title, true);
            printBoxDivider();
        }
        for (int i = 0; i < lines.length; i++) {
            printBoxLine(" " + lines[i], false);
        }
        printBoxBottom();
    }

    public void renderSectionStep(int step, int totalSteps, String title) {
        String text = String.format("Step %d/%d: %s", step, totalSteps, title);
        System.out.println();
        if (unicodeMode) {
            System.out.println(color("┌── " + text + " " + "─".repeat(Math.max(2, width - text.length() - 6)) + "┐", CYAN));
        } else {
            System.out.println(color("+-- " + text + " " + "-".repeat(Math.max(2, width - text.length() - 6)) + "+", CYAN));
        }
    }

    public void renderProgressBar(String label, int current, int capacity, int barWidth) {
        double ratio = capacity > 0 ? (double) current / capacity : 0.0;
        int filled = (int) Math.round(ratio * barWidth);
        if (filled > barWidth) filled = barWidth;
        int empty = barWidth - filled;

        String fillChar = unicodeMode ? "█" : "#";
        String emptyChar = unicodeMode ? "░" : "-";

        StringBuilder bar = new StringBuilder();
        for (int i = 0; i < filled; i++) bar.append(fillChar);
        for (int i = 0; i < empty; i++) bar.append(emptyChar);

        int pct = (int) Math.round(ratio * 100);
        String meter = "[" + bar.toString() + "] " + pct + "% (" + current + "/" + capacity + ")";

        System.out.printf("  %-24s %s%n", label, meter);
    }

    /** Fill warning in words, icon and colour (spec P1). */
    private String badge(CollectionContainer c) {
        String w = c.getWarning();
        if (w.equals("FULL")) return color("[!!] Full", RED);
        if (w.equals("NEARLY_FULL")) return color("[!] Nearly full", YELLOW);
        return color("[+] OK", GREEN);
    }

    public void renderContainerDashboard(CollectionContainer[] containers, int count) {
        printBoxTop();
        printBoxLine(centerText("STORAGE CONTAINER FILL & PICKUP STATUS", width - 4), true);
        printBoxDivider();

        printBoxLine("  SHARPS CONTAINERS (Rigid Biohazard Stream):", true);
        boolean hasSharps = false;
        for (int i = 0; i < count; i++) {
            CollectionContainer c = containers[i];
            if (c instanceof SharpsContainer) {
                hasSharps = true;
                String label = c.getContainerId() + " (" + c.getStatus() + ")";
                renderProgressBar(label, c.getCurrentCount(), c.getCapacity(), 16);
                if ("ACTIVE".equalsIgnoreCase(c.getStatus())) System.out.println("      " + badge(c));
            }
        }
        if (!hasSharps) {
            System.out.println("    (No active sharps containers configured)");
        }

        System.out.println();
        printBoxLine("  PEN-BODY CONTAINERS (Pharmaceutical Recycling Stream):", true);
        boolean hasPenBody = false;
        for (int i = 0; i < count; i++) {
            CollectionContainer c = containers[i];
            if (c instanceof PenBodyContainer) {
                hasPenBody = true;
                String label = c.getContainerId() + " (" + c.getStatus() + ")";
                renderProgressBar(label, c.getCurrentCount(), c.getCapacity(), 16);
                if ("ACTIVE".equalsIgnoreCase(c.getStatus())) System.out.println("      " + badge(c));
            }
        }
        if (!hasPenBody) {
            System.out.println("    (No active pen-body containers configured)");
        }

        printBoxBottom();
    }

    public void renderMenu(String menuTitle, String[] options, String footerHint) {
        System.out.println();
        printBoxTop();
        printBoxLine(" " + menuTitle, true);
        printBoxDivider();
        for (int i = 0; i < options.length; i++) {
            printBoxLine("  " + options[i], false);
        }
        if (footerHint != null && !footerHint.isEmpty()) {
            printBoxDivider();
            printBoxLine(" " + footerHint, false);
        }
        printBoxBottom();
    }

    public void printSuccess(String message) {
        System.out.println(color("[SUCCESS] " + message, GREEN));
    }

    public void printError(String message) {
        System.out.println(color("[ERROR] " + message, RED));
    }

    public void printWarning(String message) {
        System.out.println(color("[WARNING] " + message, YELLOW));
    }

    // Box-drawing primitives
    private void printBoxTop() {
        char tl = unicodeMode ? '┌' : '+';
        char tr = unicodeMode ? '┐' : '+';
        char h = unicodeMode ? '─' : '-';
        System.out.print(tl);
        for (int i = 0; i < width - 2; i++) System.out.print(h);
        System.out.println(tr);
    }

    private void printBoxBottom() {
        char bl = unicodeMode ? '└' : '+';
        char br = unicodeMode ? '┘' : '+';
        char h = unicodeMode ? '─' : '-';
        System.out.print(bl);
        for (int i = 0; i < width - 2; i++) System.out.print(h);
        System.out.println(br);
    }

    private void printBoxDivider() {
        char l = unicodeMode ? '├' : '+';
        char r = unicodeMode ? '┤' : '+';
        char h = unicodeMode ? '─' : '-';
        System.out.print(l);
        for (int i = 0; i < width - 2; i++) System.out.print(h);
        System.out.println(r);
    }

    /** A horizontal rule for tables. */
    public String rule(int length) {
        return (unicodeMode ? "─" : "-").repeat(length);
    }

    /** One boxed line; longer text is wrapped, never cut off. */
    private void printBoxLine(String content, boolean bold) {
        while (content.length() > width - 4) {
            int cut = content.lastIndexOf(' ', width - 4);
            if (cut <= 3) cut = width - 4;
            printBoxRow(content.substring(0, cut), bold);
            content = "   " + content.substring(cut).trim();
        }
        printBoxRow(content, bold);
    }

    private void printBoxRow(String content, boolean bold) {
        char v = unicodeMode ? '│' : '|';
        int padding = (width - 4) - content.length();
        StringBuilder sb = new StringBuilder();
        sb.append(v).append(" ");
        if (bold && useColor) sb.append(BOLD);
        sb.append(content);
        if (bold && useColor) sb.append(RESET);
        for (int i = 0; i < padding; i++) sb.append(' ');
        sb.append(" ").append(v);
        System.out.println(sb.toString());
    }

    private String centerText(String text, int targetWidth) {
        if (text.length() >= targetWidth) return text;
        int left = (targetWidth - text.length()) / 2;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < left; i++) sb.append(' ');
        sb.append(text);
        return sb.toString();
    }
}
