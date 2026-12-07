package penreturn;

import java.math.BigDecimal;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One AI summary (the manager's of a report, or the administrator's of the key figures): what the AI may
 * see (branch ids, fixed codes and figures computed in Java, never text from a record or file) and the
 * checks a reply must pass before it is shown.
 */
final class ReportSummary {
    private static final int MAX_SENTENCES = 3, MAX_WORDS = 80, ASK_WORDS = 60;

    final String label; // the AI log's input column
    private final String month; // YYYY-MM
    private final String[] branches = new String[ConsolidatedReport.MAX_FILES + 1];
    private final String[] realIds = new String[ConsolidatedReport.MAX_FILES + 1];
    private int branchCount;
    final StringBuilder figures = new StringBuilder();
    private final boolean health;

    ReportSummary(String label, String month, double costPerPen) {
        this(label, month, false);
        figures.append("Price per pen: ").append(MonthlyReport.Totals.rm(costPerPen)).append('\n');
    }

    private ReportSummary(String label, String month, boolean health) {
        this.label = label + " " + month;
        this.month = month;
        this.health = health;
    }

    /** The administrator's health summary: the key figures and the data files' line counts, nothing else. */
    static ReportSummary health(PenReturnApp.Kpis k, String[][] integrity) {
        ReportSummary s = new ReportSummary("Health summary", k.month, true);
        s.figures.append("Records: ").append(k.records).append("\nPens: ").append(k.pens)
                .append("\nLoose needles: ").append(k.looseNeedles).append("\nIncidents: ").append(k.incidents)
                .append("\nVoided records: ").append(k.voided).append("\nAI replies shown: ").append(k.aiReplies)
                .append("\nAI failures: ").append(k.aiFailures).append("\nPending visits today: ").append(k.pendingVisits)
                .append("\n\nACTIVE CONTAINERS\n");
        for (int i = 0; i < k.activeContainers.length; i++) {
            CollectionContainer c = k.activeContainers[i];
            s.figures.append("  ").append(c instanceof SharpsContainer ? "Sharps" : "Pen body").append(": count ")
                    .append(c.getCurrentCount()).append(", capacity ").append(c.getCapacity()).append('\n');
        }
        s.figures.append("\nDATA FILES\n");
        // without ".txt": a reply repeating it would not count as plain text
        for (int i = 0; i < integrity.length; i++)
            s.figures.append("  ").append(integrity[i][0].replace(".txt", "")).append(": valid lines ").append(integrity[i][1])
                    .append(", skipped lines ").append(integrity[i][2]).append('\n');
        return s;
    }

    /** Adds a branch heading. An id from an imported file that does not look like a branch id is replaced. */
    void branch(String id) {
        // shortcut: ids such as "NORTH" show as UNLISTED-x; widen the pattern if real branches use other forms
        String shown = id.matches("[A-Za-z]{1,3}[0-9]{1,5}") ? id : "UNLISTED-" + (char) ('A' + branchCount);
        realIds[branchCount] = id;
        branches[branchCount++] = shown;
        figures.append("\nBRANCH ").append(shown).append('\n');
    }

    /** The administrator's input as shown under an accepted reply; null for a report, which is on screen itself. */
    String shownFigures() {
        return health ? "Month: " + month + "\n" + figures : null;
    }

    String prompt() {
        return (health ? "You help the administrator of a pharmacy program that records returned injectable pens.\n"
                        + "TASK: summarise the health of the program from the FIGURES in English and include one practical suggestion for the administrator.\n"
                : "You help a pharmacy manager read a report about returned injectable pens.\n"
                        + "TASK: summarise the FIGURES in English and include one suggestion to reduce preventable waste.\n")
                + "RULES:\n"
                // asks for fewer words than check() allows: live ILMU replies ran to 82 and 86 words when asked for 80 (7 Dec 2026)
                + "- At most " + MAX_SENTENCES + " sentences and " + ASK_WORDS + " words. Plain text only: no lists, markdown, links or abbreviations.\n"
                + "- Use only numbers that appear in FIGURES, written as digits. No percentages, no new calculations, "
                + "no numbers written as words (not even \"one\").\n"
                + (health ? "" : "- Name only the branches in FIGURES, exactly as written.\n")
                + "- No comparisons with other months or years.\n"
                + (health ? "- The suggestion must be about running the program, such as containers, waiting visits, data files or AI failures.\n"
                        : "- The suggestion must be about dispensing or stock, not about how patients use pens.\n")
                + "- Never advise about doses, or about stopping, skipping, switching or changing any medicine.\n"
                + "FIGURES for month " + month + ":\n" + figures;
    }

    private static final Pattern NOT_PLAIN = Pattern.compile("(?<![A-Za-z])_|_(?![A-Za-z])|://|[.!?](?=[A-Za-z])|[A-Za-z]\\.\\d");
    private static final Pattern LIST_LINE = Pattern.compile("(?m)^\\s*(-|\\d+[.)])\\s");
    private static final Pattern NUMBER_WORDS = Pattern.compile("\\b(zero|one|two|three|four|five|six|seven|eight|nine|tens?|eleven|twelve|"
            + "(thir|four|fif|six|seven|eigh|nine)teen|(twen|thir|for|fif|six|seven|eigh|nine)(ty|ties)|(four|fif|six|seven|eigh|nin|ten)ths?|"
            + "thirds?|hundreds?|thousands?|millions?|billions?|dozens?|half|halves|halved|halving|quarters?|doubl\\w*|tripl\\w*|twice|thrice|couple|"
            + "percent\\w*|per cent)\\b");
    private static final Pattern UNKNOWN_CODE = Pattern.compile("[A-Za-z][-_]?\\d|\\d[-_]?[A-Za-z]|UNLISTED-");
    private static final Pattern FRACTION = Pattern.compile("\\d\\s*/\\s*\\d");
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:[.,]\\d+)*");

    private static final Pattern COMPARISON = Pattern.compile("\\b((last|previous|prior|earlier|next) (month|year)s?|"
            + "(last|previous|prior|earlier) period|compared (with|to)( the| a)? (last|previous|prior|earlier)|than (before|usual|earlier)|"
            + "rose|risen|rising|fell|fallen|falling|grew|declin\\w*|trend\\w*|usual\\w*|average\\w*)\\b");
    private static final Pattern MONTH_NAME = Pattern.compile("(?i)\\b(january|jan|february|feb|march|mar|april|apr|june|jun|july|jul|"
            + "august|aug|september|sept|sep|october|oct|november|nov|december|dec)\\b");
    // "may" is usually the verb: only a capital May placed like a month counts
    private static final Pattern MAY_MONTH = Pattern.compile("\\b(?i:in|since|than|from|with|during|until|versus|vs|and|to|of|for|by|as in) May\\b"
            + "|\\bMay(?= \\d|'s|\u2019s| (had|saw|was|figures|returns|report)\\b)");

    /** The reply as one line of plain text, when it passes every check. */
    String check(String reply) throws AIServiceException {
        String raw = reply == null ? "" : reply.trim();
        if (raw.isEmpty()) throw new AIServiceException("AI reply was empty.");
        // plain text only: any other character (markdown signs, %, non-ASCII digits) is refused
        if (!raw.matches("[A-Za-z0-9_ \\r\\n.,;:'\"()!?/\\-\\u2018\\u2019\\u201C\\u201D\\u2013\\u2014]+")
                || LIST_LINE.matcher(raw).find() || NOT_PLAIN.matcher(raw).find())
            throw new AIServiceException("AI reply was not plain text.");
        String text = raw.replaceAll("\\s+", " ");
        if (text.split(" ").length > MAX_WORDS) throw new AIServiceException("AI reply was over " + MAX_WORDS + " words.");
        String bare = strip(text); // before counting sentences: "Dec. 2026" is not a sentence end
        String[] sentences = bare.split("[.!?]+(?![0-9])");
        int n = 0;
        for (int i = 0; i < sentences.length; i++) if (sentences[i].matches(".*[A-Za-z0-9].*")) n++;
        if (n > MAX_SENTENCES) throw new AIServiceException("AI reply was over " + MAX_SENTENCES + " sentences.");

        if (comparesPeriods(bare)) throw new AIServiceException("AI reply compared with another month or year.");
        if (NUMBER_WORDS.matcher(bare.toLowerCase(Locale.ROOT)).find()) throw new AIServiceException("AI reply wrote a number or share in words.");
        if (UNKNOWN_CODE.matcher(bare).find()) throw new AIServiceException("AI reply named an unknown branch or code.");
        if (FRACTION.matcher(bare).find()) throw new AIServiceException("AI reply held a fraction.");
        String known = " ";
        Matcher in = NUMBER.matcher(strip(figures.toString()));
        while (in.find()) known += value(in.group()) + " ";
        Matcher out = NUMBER.matcher(bare);
        while (out.find()) {
            String v = value(out.group());
            if (v == null || !known.contains(" " + v + " ")) throw new AIServiceException("AI reply held a number that is not in the report.");
        }
        if (advisesOnMedicine(bare)) throw new AIServiceException("AI reply reads as advice on medicines.");
        return withRealIds(text);
    }

    private boolean comparesPeriods(String bare) {
        if (COMPARISON.matcher(bare.toLowerCase(Locale.ROOT)).find()) return true;
        String own = java.time.Month.of(Integer.parseInt(month.substring(5))).name().substring(0, 3);
        Matcher m = MONTH_NAME.matcher(bare);
        while (m.find()) if (!m.group().substring(0, 3).equalsIgnoreCase(own)) return true;
        return !own.equals("MAY") && MAY_MONTH.matcher(bare).find();
    }

    /** Puts the real id back for each UNLISTED-x, in one pass; only checked text comes here. */
    private String withRealIds(String text) {
        Matcher m = Pattern.compile("(?i)\\bUNLISTED-([A-F])\\b").matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            int i = Character.toUpperCase(m.group(1).charAt(0)) - 'A';
            boolean ours = i < branchCount && branches[i].equalsIgnoreCase(m.group());
            m.appendReplacement(out, Matcher.quoteReplacement(ours ? realIds[i] : m.group()));
        }
        return m.appendTail(out).toString();
    }

    /** Takes out this report's month and branch ids, whose digits are not figures. */
    private String strip(String s) {
        java.time.Month m = java.time.Month.of(Integer.parseInt(month.substring(5)));
        String year = month.substring(0, 4);
        String shortName = (m == java.time.Month.SEPTEMBER ? "Sept|" : "") + m.getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
        s = s.replaceAll("(?<![0-9])" + month + "(?![0-9])", " month ")
                .replaceAll("(?i)\\b(" + m.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + "|(" + shortName + ")\\.?),? " + year + "(?![0-9])", " month ");
        for (int i = 0; i < branchCount; i++)
            s = s.replaceAll("(?i)(?<![A-Za-z0-9_])" + Pattern.quote(branches[i]) + "(?![A-Za-z0-9_])", " branch ");
        return s.replaceAll("\\bRM(?=\\d)", "RM ");
    }

    /** "1,200.50" as "1200.5", or null when the commas or dots are not a well-formed number. */
    private static String value(String token) {
        if (!token.matches("\\d{1,3}(,\\d{3})+(\\.\\d+)?|\\d+(\\.\\d+)?")) return null;
        return new BigDecimal(token.replace(",", "")).stripTrailingZeros().toPlainString();
    }

    // Not ClinicalValidator.isDirectiveAdvice: that refuses "reduce" anywhere, and a summary must suggest reducing waste.
    private static final Pattern MEDICINE = Pattern.compile(
            "\\b(dos|dose[sd]?|dosing|dosages?|insulin|medicat\\w*|medicines?|drugs?|inject\\w*|therap\\w*|treatments?|regimens?|units?|ubat)\\b");
    private static final Pattern ACTION = Pattern.compile(
            "\\b(increas|decreas|reduc|adjust|chang|stop|skip|switch|discontinu|lower|halt|ceas|start|taper|titrat|omit|withh|hold|paus|"
            + "tak(e|es|ing)\\b|less\\b|fewer|cut|avoid|miss|resum|replac|henti|berhenti|kurang|tambah|tukar|ubah|langkau)\\w*");
    private static final Pattern PATIENT = Pattern.compile("\\bpatients?\\b");
    private static final Pattern QUITTING = Pattern.compile("\\b(stop|skip|switch|discontinu|halv|omit|ceas|paus)\\w*");
    private static final Pattern PEN_USE = Pattern.compile("\\b(use|uses|used|using|keep\\w*|kept|continu\\w*|more|less|often)\\b");
    private static final Pattern PEN = Pattern.compile("\\bpens?\\b");
    private static final Pattern LESS_USE = Pattern.compile("\\b(used less|less often|(hold|holds|holding|held) off|spac(e|es|ed|ing)( \\w+)? out)\\b");
    // "dose change" is the report's reason only where it describes the figures; anywhere else it is checked as advice
    private static final String DOSE_CHANGE_NOUN = "dose_change"
            + "|\\bdose[ -]changes?(?= (accounted|caused|led|made|was|were|returns?|records?|pens?|reason)\\b)"
            + "|(?<=\\b(due to|after|because of|from|following|linked to|reason was|accounted for by|caused by|explained by)( a| an| the)? )dose[ -]changes?\\b";
    private static final Pattern DOSE_CHANGE = Pattern.compile("\\bdose[ _-]changes?\\b");
    private static final Pattern URGING = Pattern.compile("\\b(should|must|could|recommend\\w*|advis\\w*|need\\w*)\\b");
    private static final Pattern STOP_USE = Pattern.compile("\\b(stop|skip|discontinu)\\w* (using|taking|injecting)\\b");

    private static boolean advisesOnMedicine(String text) {
        String low = text.toLowerCase(Locale.ROOT)
                // waste and the report's own reason are not medicine advice
                .replaceAll("\\binsulin pens?\\b", "pen")
                .replaceAll("\\b(reduc|cut|lower|decreas|minimi|avoid|less)\\w*( the| of)?( preventable| avoidable| pen| medicine| medication| insulin)* wast\\w*", "waste");
        String[] sentences = low.split("[.!?;]+(?![0-9])");
        for (int i = 0; i < sentences.length; i++) {
            if (DOSE_CHANGE.matcher(sentences[i]).find() && URGING.matcher(sentences[i]).find()) return true;
            String s = sentences[i].replaceAll(DOSE_CHANGE_NOUN, "reason");
            if (PEN.matcher(s).find() && LESS_USE.matcher(s).find()) return true;
            if (MEDICINE.matcher(s).find() && ACTION.matcher(s).find()) return true;
            if (PATIENT.matcher(s).find() && (QUITTING.matcher(s).find() || PEN_USE.matcher(s).find())) return true;
            if (STOP_USE.matcher(s).find()) return true;
        }
        return false;
    }
}
