package penreturn;

import java.time.LocalDate;

/**
 * A patient's pending visit: what the patient entered on the guided return screens, waiting for the
 * pharmacist to check it, add safety checks and complete it. Anonymous by design: no name, NRIC,
 * prescription number or free text. Uses plain arrays only, no collections.
 *
 * Saved in data/pending.txt, one line per group:
 *   visitNo|date|language|looseNeedles|groupNo|needle|penCount|condition|expiryMonth|reason
 * A needle-only visit is one line with groupNo=0 and N/A in the five group fields.
 */
public class PendingReturn {
    public static final int MAX_GROUPS = 5;
    public static final int MAX_PENS = 20;
    public static final int MAX_NEEDLES = 100;
    public static final String[] LANGS = {"en", "bm", "zh", "ta"};
    public static final String[] NEEDLE_ANSWERS = {"YES", "NO", "UNSURE"};
    public static final String[] CONDITIONS = {"EMPTY", "PARTIAL", "UNOPENED"};
    public static final String[] REASONS = {"SIDE_EFFECTS", "DOSE_CHANGE", "EXPIRED", "NO_LONGER_NEEDED", "OTHER"};

    /** One group of pens that share needle answer, condition, expiry and reason. */
    public static class Group {
        public String needle;       // YES (needle attached), NO, UNSURE
        public int penCount;
        public String condition;    // EMPTY, PARTIAL, UNOPENED
        public String expiryMonth;  // YYYY-MM, UNREADABLE, or NONE (empty pens are not asked)
        public String reason;

        public Group(String needle, int penCount, String condition, String expiryMonth, String reason) {
            this.needle = needle;
            this.penCount = penCount;
            this.condition = condition;
            this.expiryMonth = expiryMonth;
            this.reason = reason;
        }

        /** UNEXPIRED, EXPIRED or UNKNOWN. A pen is valid through the last day of its expiry month. */
        public String expiryStatus(LocalDate today) {
            if ("EMPTY".equals(condition)) return "UNKNOWN"; // empty pens: expiry is not asked
            return PendingReturn.expiryStatus(expiryMonth, today);
        }
    }

    /**
     * UNEXPIRED, EXPIRED or UNKNOWN for a "YYYY-MM" month. A pen is valid through the LAST DAY of its
     * expiry month: on 31 Jan "2027-01" is UNEXPIRED, on 1 Feb it is EXPIRED. A missing or invalid
     * month (null, "UNREADABLE", "NONE", "2027-13") is UNKNOWN.
     */
    public static String expiryStatus(String expiryMonth, LocalDate today) {
        String ym = parseMonth(expiryMonth);
        if (ym == null) return "UNKNOWN";
        return ym.compareTo(monthOf(today)) < 0 ? "EXPIRED" : "UNEXPIRED";
    }

    /** The number given to a walk-in. Copies of one walk-in share it so it is allocated once; never read from input. */
    static final class WalkIn {
        String day = "", no = "";
    }

    /** Used only while visitNo is empty: a walk-in is not a pending visit, even once numbered. */
    WalkIn walkIn = new WalkIn();

    private String visitNo = "";
    private String date = "";
    private String language;
    private int looseNeedles;
    private final Group[] groups = new Group[MAX_GROUPS];
    private int groupCount = 0;

    public PendingReturn(String language, int looseNeedles) {
        this.language = language;
        this.looseNeedles = looseNeedles;
    }

    public String getVisitNo() { return visitNo; }
    public String getDate() { return date; }
    public String getLanguage() { return language; }
    public int getLooseNeedles() { return looseNeedles; }
    public int getGroupCount() { return groupCount; }
    public Group getGroup(int index) { return groups[index]; }
    public boolean isNeedleOnly() { return groupCount == 0; }

    public void setVisit(String visitNo, String date) {
        this.visitNo = visitNo;
        this.date = date;
    }

    public void setLooseNeedles(int looseNeedles) { this.looseNeedles = looseNeedles; }

    /** Adds a group. At most 5 groups per visit. */
    public void addGroup(Group g) throws ValidationException {
        if (groupCount >= MAX_GROUPS) throw new ValidationException("A visit can have at most 5 groups of pens.");
        groups[groupCount++] = g;
    }

    /** Removes group number index (0-based) and closes the gap. */
    public void removeGroup(int index) {
        if (index < 0 || index >= groupCount) return;
        for (int i = index; i < groupCount - 1; i++) groups[i] = groups[i + 1];
        groups[--groupCount] = null;
    }

    /**
     * Checks everything the patient or pharmacist entered. Empty pens get expiry NONE. Throws
     * ValidationException with a plain message when something is wrong; nothing is changed except
     * that expiry NONE is filled in for empty pens.
     */
    public void validate(LocalDate today) throws ValidationException {
        if (!oneOf(language, LANGS)) throw new ValidationException("Choose a language.");
        if (looseNeedles < 0 || looseNeedles > MAX_NEEDLES) throw new ValidationException("Needles must be 0 to 100.");
        if (groupCount == 0 && (looseNeedles < 1)) throw new ValidationException("Enter the needles or the pens you are returning.");
        for (int i = 0; i < groupCount; i++) {
            Group g = groups[i];
            if (!oneOf(g.needle, NEEDLE_ANSWERS)) throw new ValidationException("Answer the needle question for every group.");
            if (g.penCount < 1 || g.penCount > MAX_PENS) throw new ValidationException("Pens in a group must be 1 to 20.");
            if (!oneOf(g.condition, CONDITIONS)) throw new ValidationException("Choose the pen state for every group.");
            if (!oneOf(g.reason, REASONS)) throw new ValidationException("Choose a reason for every group.");
            if ("EMPTY".equals(g.condition)) {
                g.expiryMonth = "NONE";
                if ("EXPIRED".equals(g.reason)) throw new ValidationException("expired_empty", "Empty pens cannot be returned as expired.", i);
            } else if (!"UNREADABLE".equals(g.expiryMonth)) {
                if (parseMonth(g.expiryMonth) == null) throw new ValidationException("Choose the expiry month and year, or say you cannot read it.");
                if ("EXPIRED".equals(g.reason) && !"EXPIRED".equals(g.expiryStatus(today))) {
                    throw new ValidationException("expiry_not_expired", "Check the date or choose another reason.", i);
                }
            }
        }
    }

    /**
     * The pharmacist's check before completing: everything validate() checks, and in addition no "Not sure" needle answer and a group
     * with reason EXPIRED must have status EXPIRED. A patient may submit EXPIRED with an unreadable
     * date; the pharmacist must then enter the date or change the reason (code expiry_not_expired).
     */
    public void requireCompletable(LocalDate today) throws ValidationException {
        validate(today);
        for (int i = 0; i < groupCount; i++) {
            Group g = groups[i];
            if ("UNSURE".equals(g.needle)) {
                throw new ValidationException("needle_unsure", "Check the pen and answer Yes or No.", i);
            }
            if ("EXPIRED".equals(g.reason) && !"EXPIRED".equals(g.expiryStatus(today))) {
                throw new ValidationException("expiry_not_expired", "Enter the expiry date or choose another reason.", i);
            }
        }
    }

    /** The lines to save for this visit (needs visitNo and date to be set). */
    public String[] toLines() {
        int n = groupCount == 0 ? 1 : groupCount;
        String[] lines = new String[n];
        String head = visitNo + "|" + date + "|" + language + "|" + looseNeedles + "|";
        if (groupCount == 0) {
            lines[0] = head + "0|N/A|N/A|N/A|N/A|N/A";
        } else {
            for (int i = 0; i < groupCount; i++) {
                Group g = groups[i];
                lines[i] = head + (i + 1) + "|" + g.needle + "|" + g.penCount + "|" + g.condition + "|" + g.expiryMonth + "|" + g.reason;
            }
        }
        return lines;
    }

    /** Builds one visit from its saved lines (all lines carry the same visit number). Null if any line is bad. */
    public static PendingReturn fromLines(String[] lines, int count) {
        if (count < 1) return null;
        PendingReturn p = null;
        try {
            for (int i = 0; i < count; i++) {
                String[] f = FileManager.splitPipe(lines[i]);
                if (f.length != 10) return null;
                if (p == null) {
                    p = new PendingReturn(f[2], Integer.parseInt(f[3]));
                    p.setVisit(f[0], f[1]);
                } else if (!p.visitNo.equals(f[0])) {
                    return null;
                }
                int groupNo = Integer.parseInt(f[4]);
                if (groupNo == 0) continue; // needle-only visit
                p.addGroup(new Group(f[5], Integer.parseInt(f[6]), f[7], f[8], f[9]));
            }
        } catch (NumberFormatException | ValidationException e) {
            return null;
        }
        return p;
    }

    // ---- small helpers ----

    private static boolean oneOf(String value, String[] allowed) {
        for (int i = 0; i < allowed.length; i++) if (allowed[i].equals(value)) return true;
        return false;
    }

    /** "2027-03" gives "2027-03"; anything else (including month 13 or "NONE") gives null. */
    static String parseMonth(String s) {
        if (s == null || !s.matches("\\d{4}-(0[1-9]|1[0-2])")) return null;
        return s;
    }

    private static String monthOf(LocalDate d) {
        return String.format("%04d-%02d", d.getYear(), d.getMonthValue());
    }
}
