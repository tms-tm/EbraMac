package penreturn;

/**
 * Utility class enforcing clinical safety constraints, privacy masking, and AI reply validation.
 * Contains ZERO System.out or Scanner dependencies.
 */
public class ClinicalValidator {

    /**
     * Privacy compliance helper: masks any 12-digit NRIC-like sequence (with or without hyphens)
     * using manual character scanning (pure loops, no regex).
     *
     * @param input Raw text containing potential sensitive identifiers
     * @return Sanitized text with 12-digit sequences replaced by [ID_MASKED]
     */
    public static String maskSensitiveNumbers(String input) {
        if (input == null || input.isEmpty()) return "";

        StringBuilder sb = new StringBuilder();
        int len = input.length();
        int i = 0;

        while (i < len) {
            char c = input.charAt(i);

            // Check if current character starts a numeric sequence
            if (Character.isDigit(c)) {
                // Ensure word boundary: character before i must not be digit or letter
                boolean leftBoundary = (i == 0) || (!Character.isLetterOrDigit(input.charAt(i - 1)));

                if (leftBoundary) {
                    // Probe forward to count digits in this candidate token
                    int j = i;
                    int digitCount = 0;

                    while (j < len) {
                        char current = input.charAt(j);
                        if (Character.isDigit(current)) {
                            digitCount++;
                            j++;
                        } else if (current == '-') {
                            // Hyphen must be followed by a digit and not at the end
                            if (j + 1 < len && Character.isDigit(input.charAt(j + 1))) {
                                j++;
                            } else {
                                break;
                            }
                        } else {
                            break;
                        }
                    }

                    // Ensure right word boundary
                    boolean rightBoundary = (j >= len) || (!Character.isLetterOrDigit(input.charAt(j)));

                    // If exactly 12 digits were found within word boundaries, mask it
                    if (digitCount == 12 && rightBoundary) {
                        sb.append("[ID_MASKED]");
                        i = j;
                        continue;
                    }
                }
            }

            sb.append(c);
            i++;
        }

        return sb.toString();
    }

    /**
     * Masks the 12-digit ID (see maskSensitiveNumbers) and also any run of 7 or more digits (phone
     * numbers, card numbers), allowing '-', ' ' or '.' between digit groups. Used on patient chat text
     * before it can reach the AI.
     */
    public static String maskLongNumbers(String input) {
        String s = maskSensitiveNumbers(input);
        StringBuilder sb = new StringBuilder();
        int len = s.length();
        int i = 0;
        while (i < len) {
            if (Character.isDigit(s.charAt(i))) {
                int j = i;
                int digits = 0;
                int lastDigitEnd = i;
                while (j < len) {
                    char c = s.charAt(j);
                    if (Character.isDigit(c)) { digits++; j++; lastDigitEnd = j; }
                    else if (Character.isLetter(c)) break;
                    else { // a gap of up to 4 non-letters (" - ", " / ", en-dash, ".") between digits stays inside the number
                        int k = j;
                        while (k < len && k - j < 4 && !Character.isLetterOrDigit(s.charAt(k))) k++;
                        if (k < len && k > j && Character.isDigit(s.charAt(k))) j = k; else break;
                    }
                }
                if (digits >= 7) { sb.append("[NUM_MASKED]"); i = lastDigitEnd; continue; }
                sb.append(s, i, lastDigitEnd);
                i = lastDigitEnd;
                continue;
            }
            sb.append(s.charAt(i));
            i++;
        }
        return sb.toString();
    }

    // Advice words in bm, zh and ta (stop, increase, decrease, skip, change, dose) plus number words, which an
    // AI-written question must never contain. Counselling lines use isDirectiveAdvice instead.
    private static final String[] ADVICE_WORDS = {
        "hentikan", "berhenti", "tingkatkan", "kurangkan", "langkau", "tukar", "dos ",
        "停", "增加", "减少", "跳过", "改用", "剂量", "三", "两", "二", "四", "五", "十",
        "நிறுத்த", "அதிகரி", "குறை", "தவிர்", "மாற்ற", "அளவு"};

    // A patient asking for advice: a question cue together with an action word (stop, skip, reduce, dose...), or a '?'
    // with an action word, or a "how much insulin" style question. Words like "insulin" or "ubat" alone never count,
    // so "Is it ok to return 3 insulin pens?" and "Boleh saya pulangkan ubat?" are normal return questions.
    // Number words are NOT here, so "三支笔" (three pens) is fine; "my dose was changed" is a normal return reason.
    private static final String[] ADVICE_CUES = {
        "should i", "shall i", "is it safe", "is it ok", "can i stop", "can i skip", "can i reduce", "can i take",
        "boleh saya", "patut saya", "patut ke", "selamat ke", "perlu ke",
        "我应该", "我可以", "可以吗", "要不要", "安全吗", "能不能",
        "வேண்டுமா", "லாமா", "பாதுகாப்பா"};
    private static final String[] DOSE_QUESTIONS = {
        "how much insulin", "how many units", "what dose", "berapa unit", "berapa dos", "多少单位", "几个单位", "多少剂量", "எத்தனை அலகு"};
    // Action terms only. "kurang" alone is left out because it also means "not quite" in Malay.
    private static final String[] ACTION_TERMS = {
        "dose", "dos ", "units", "stop", "skip", "reduce", "increase", "decrease", "berhenti", "hentikan", "kurangkan",
        "tingkatkan", "langkau", "剂量", "停", "减", "增加", "跳过", "அளவு", "நிறுத்த", "குறை", "அதிகரி", "தவிர்"};

    private static boolean containsAny(String low, String[] words) {
        for (int i = 0; i < words.length; i++) if (low.contains(words[i])) return true;
        return false;
    }

    /** True if an AI-written line contains a bm/zh/ta advice word or a number word. */
    public static boolean containsAdvice(String text) {
        return text != null && containsAny(text.toLowerCase(), ADVICE_WORDS);
    }

    /** True if a patient's message asks for medical advice (should I stop, how much insulin...), in en/bm/zh/ta. */
    public static boolean asksForAdvice(String text) {
        if (text == null) return false;
        String low = text.toLowerCase() + " ";
        if (containsAny(low, DOSE_QUESTIONS)) return true;
        if (!containsAny(low, ACTION_TERMS)) return false;
        return containsAny(low, ADVICE_CUES) || low.contains("?") || low.contains("\uFF1F");
    }

    /**
     * Rejects a free-text note that holds a run of 9 or more digits (a hyphen, space or dot between digits
     * does not break the run), so ID, phone and card numbers never reach the files. Null and "" are fine.
     */
    public static void requireNoLongNumber(String note) throws ValidationException {
        if (note == null) return;
        int run = 0;
        for (int i = 0; i < note.length(); i++) {
            char c = note.charAt(i);
            if (Character.isDigit(c)) {
                if (++run >= 9) throw new ValidationException("note_number", "Remove the long number from the note.");
            } else if (!((c == '-' || c == ' ' || c == '.') && run > 0 && i + 1 < note.length() && Character.isDigit(note.charAt(i + 1)))) {
                run = 0;
            }
        }
    }

    /**
     * Sanitizes pipe characters by replacing with '/' to protect pipe-delimited storage files.
     */
    public static String sanitizePipe(String s) {
        if (s == null) return "";
        return s.replace('|', '/');
    }

    // ---- counselling filter: directive advice about dose changes, stopping, skipping or switching (en, bm) ----
    // Deliberately narrower than spec 5.7 (user decision): a plain history question may use these words.
    // A sentence with an action word passes only when it is such a question; anything unsure is rejected.

    // Word forms: matched anywhere inside a word (stopping, menghentikan, dikurangkan). nambah, ningkat, ngurang,
    // nukar, nangguh and nurun are the forms where the Malay prefix swallows the first letter.
    private static final String[] ADVICE_STEMS = {
        "increas", "decreas", "reduc", "adjust", "stop", "skip", "switch", "discontinu", "doubl", "halv", "lower",
        "fewer", "tambah", "nambah", "tingkat", "ningkat", "naik", "kurang", "ngurang", "turun", "nurun", "henti", "langkau",
        "tangguh", "nangguh", "tukar", "nukar", "ubah", "ganti", "laras", "suaikan", "separuh", "tinggal", "ninggal", "beralih",
        "ngelak", "dielak"};
    // Matched only at the start of a word: "vomit", "household" and "selaku" are not advice.
    private static final String[] ADVICE_PREFIXES = {"paus", "hold", "withh", "omit", "miss", "avoid", "ceas", "half", "elak"};
    private static final String[] ADVICE_PHRASES = {
        "take more", "take less", "inject more", "inject less", "use more", "use less", "do not take", "don't take",
        "do not use", "don't use", "do not inject", "don't inject", "never use", "never take", "never inject", "not continue",
        "quit", "quits", "quitting", "leave out", "leaving out", "left out", "go back to", "going back to", "cut down",
        "cut back", "cut your", "jangan ambil", "jangan guna", "jangan suntik", "tak payah", "tidak perlu"};
    // "try a different insulin", "use the other pen"
    private static final String OTHER_PRODUCT =
        ".* (try|tries|tried|trying|use|uses|used|using) (a |an |the |your )?(another|other|different) (insulin|pen).*";
    // How a plain history question starts.
    private static final String[] HISTORY_OPENERS = {
        "why did", "why was", "why were", "why have you", "why has", "when did", "when was", "when were", "did you",
        "did your", "did the", "did anyone", "have you", "has your", "has the", "has anyone", "had you", "was your",
        "was the", "was this", "were you", "were your", "do you ever", "what made you", "what led", "how long ago",
        "how often", "how many times", "who", "what was the reason", "is there a reason", "were the",
        "mengapa", "kenapa", "bila", "bilakah", "adakah", "pernahkah", "sudahkah", "apakah sebab", "apa sebab",
        "siapa", "berapa kerap", "berapa kali"};
    // Words, word beginnings and phrases that turn a question into a suggestion.
    private static final String[] SUGGESTION_WORDS = {
        "should", "shouldn't", "could", "can", "can't", "would", "wouldn't", "will", "won't", "must", "need", "needs",
        "ought", "may", "might", "shall", "please", "instead", "then", "better", "best", "safe", "safer", "know",
        "want", "wish", "try", "tries", "tried", "trying", "until", "sehingga",
        "sila", "jangan", "cuba", "mencuba", "mahu", "mahukah", "nak", "ingin", "akan", "mari", "tolong", "pastikan",
        "sebaiknya"};
    private static final String[] SUGGESTION_STEMS = {
        "consider", "recommend", "advis", "suggest", "think", "thought",
        "patut", "harus", "perlu", "boleh", "elok", "wajar", "mesti", "pertimbang", "fikir", "terfikir", "cadang",
        "nasihat", "dinasihat", "disaran", "sarankan"};
    private static final String[] SUGGESTION_PHRASES = {
        "did you not", "have you not", "reason not", "reason to", "kenapa tidak", "kenapa tak", "mengapa tidak", "mengapa tak", "lebih baik",
        "apa kata", "bagaimana kalau"};
    private static final String[] DOSE_NOUNS = {"dose", "insulin", "medic", " ubat", " dos "};
    // Polite openings taken off before the checks; what follows must still be a plain history question.
    private static final String[] LEAD_INS = {
        "can you tell me", "could you tell me", "can you share with me", "could you share with me", "can you share",
        "could you share", "bolehkah anda beritahu saya", "bolehkah anda beritahu"};
    private static final String[] INDIRECT_OPENERS = {"why you", "when you", "how often you", "whether you have", "if you have"};
    private static final String[] NEGATIONS = {" not ", " never ", "n't ", " still ", " rather than ", " instead ", " tidak ", " tak ", " belum "};

    /** True if the text advises or suggests a dose change, stopping, skipping or switching (English or Malay). */
    public static boolean isDirectiveAdvice(String text) {
        if (text == null) return false;
        String[] sentences = text.toLowerCase().replace('\u2019', '\'').split("(?<=[.!?])|[;:\\n\\u2013\\u2014]| - ");
        for (int i = 0; i < sentences.length; i++) {
            String s = words(sentences[i]);
            boolean polite = false;
            for (int k = 0; k < LEAD_INS.length && !polite; k++) {
                if (s.startsWith(" " + LEAD_INS[k] + " ")) {
                    s = s.substring(LEAD_INS[k].length() + 1);
                    polite = true;
                }
            }
            if (!hasAction(s)) continue;
            boolean history = startsWithAny(s, HISTORY_OPENERS) || polite && startsWithAny(s, INDIRECT_OPENERS);
            if (containsAny(s, NEGATIONS)) history = false; // "why haven't you ... yet?" pushes towards the action
            if (!sentences[i].trim().endsWith("?") || !history || suggests(s)) return true;
            // "Did it hurt so stop using it?": a later clause that opens with the action word is an instruction
            String[] clauses = sentences[i].split(",|\\bso\\b|\\bthen\\b");
            for (int c = 1; c < clauses.length; c++) {
                String[] w = words(clauses[c]).trim().split(" ");
                int first = w.length > 1 && (w[0].equals("and") || w[0].equals("just") || w[0].equals("dan") || w[0].equals("jadi")) ? 1 : 0;
                if (hasAction(" " + w[first] + " ")) return true;
            }
        }
        return false;
    }

    /** The words of a text, each with one space on both sides. */
    private static String words(String s) {
        return " " + s.replaceAll("[^\\p{L}']+", " ").trim() + " ";
    }

    private static boolean hasAction(String s) {
        if (containsAny(s, ADVICE_STEMS) || containsPhrase(s, ADVICE_PHRASES) || s.matches(OTHER_PRODUCT)) return true;
        for (int i = 0; i < ADVICE_PREFIXES.length; i++) if (s.contains(" " + ADVICE_PREFIXES[i])) return true;
        return s.contains(" chang") && containsAny(s, DOSE_NOUNS);
    }

    private static boolean containsPhrase(String s, String[] phrases) {
        for (int i = 0; i < phrases.length; i++) if (s.contains(" " + phrases[i] + " ")) return true;
        return false;
    }

    private static boolean startsWithAny(String s, String[] openers) {
        for (int i = 0; i < openers.length; i++) if (s.startsWith(" " + openers[i] + " ")) return true;
        return false;
    }

    private static boolean suggests(String s) {
        for (int i = 0; i < SUGGESTION_STEMS.length; i++) if (s.contains(" " + SUGGESTION_STEMS[i])) return true;
        return containsPhrase(s, SUGGESTION_WORDS) || containsPhrase(s, SUGGESTION_PHRASES);
    }

    /**
     * Accepts exactly 3 lines numbered 1 to 3 ("1." or "1)"), each at most 25 words after the number, made only
     * of questions, with no digit, no "unit(s)" and no directive advice (isDirectiveAdvice). Blank lines are ignored.
     *
     * @param reply Raw extracted AI response text
     * @return the 3 lines
     * @throws AIServiceException if any rule is broken
     */
    public static String[] validateAndExtractLines(String reply) throws AIServiceException {
        if (reply == null || reply.trim().isEmpty()) {
            throw new AIServiceException("AI reply was empty or null.");
        }

        String[] rawLines = reply.split("\\r?\\n|\\r");
        String[] validQuestions = new String[3];
        int count = 0;

        for (int i = 0; i < rawLines.length; i++) {
            String line = rawLines[i].trim();
            if (line.isEmpty()) continue;
            if (count == 3) throw new AIServiceException("AI reply exceeded the maximum limit of 3 lines.");
            String number = String.valueOf(count + 1);
            if (!line.startsWith(number + ".") && !line.startsWith(number + ")")) {
                throw new AIServiceException("AI line " + number + " does not start with its number.");
            }
            String question = line.substring(2).trim();
            if (question.isEmpty()) throw new AIServiceException("AI line " + number + " is empty.");
            int words = question.split("\\s+").length;
            if (words > 25) throw new AIServiceException("AI line " + number + " exceeded length limit (" + words + " words).");
            String[] sentences = question.split("(?<=[.!?])");
            for (int k = 0; k < sentences.length; k++) {
                if (!sentences[k].trim().isEmpty() && !sentences[k].trim().endsWith("?")) {
                    throw new AIServiceException("AI line " + number + " is not a question.");
                }
            }
            if (question.matches(".*\\p{N}.*") || words(question.toLowerCase()).matches(".* units? .*")) {
                throw new AIServiceException("AI line " + number + " contains a number or a unit.");
            }
            if (isDirectiveAdvice(question)) {
                throw new AIServiceException("AI line " + number + " reads as advice on dose, stopping, skipping or switching.");
            }
            validQuestions[count++] = line;
        }

        if (count != 3) {
            throw new AIServiceException("AI reply provided " + count + " questions instead of exactly 3.");
        }

        return validQuestions;
    }
}
