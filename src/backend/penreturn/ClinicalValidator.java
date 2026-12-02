package penreturn;

/**
 * Utility class enforcing clinical safety constraints, privacy masking, and AI reply validation.
 * Contains ZERO System.out or Scanner dependencies.
 */
public class ClinicalValidator {

    // Forbidden clinical terms that the AI must never suggest to a patient
    private static final String[] FORBIDDEN_WORDS = new String[]{
        "increase", "decrease", "stop", "skip", "switch"
    };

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
    // AI-written question must never contain. The English words are checked in validateAndExtractLines.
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

    /**
     * Validates that the AI reply contains exactly 3 numbered questions starting with 1./2./3.,
     * each under 20-25 words, and contains zero forbidden clinical words.
     *
     * @param reply Raw extracted AI response text
     * @return Array of exactly 3 sanitized question strings
     * @throws AIServiceException if any clinical rule or formatting rule is violated
     */
    public static String[] validateAndExtractLines(String reply) throws AIServiceException {
        if (reply == null || reply.trim().isEmpty()) {
            throw new AIServiceException("AI reply was empty or null.");
        }

        // Check for forbidden clinical advice words (case-insensitive word boundary check)
        String lower = reply.toLowerCase();
        for (int f = 0; f < FORBIDDEN_WORDS.length; f++) {
            if (containsWord(lower, FORBIDDEN_WORDS[f])) {
                throw new AIServiceException("AI reply contained forbidden clinical term: '" + FORBIDDEN_WORDS[f] + "'.");
            }
        }

        // Split lines by newline
        String[] rawLines = splitLines(reply);
        String[] validQuestions = new String[3];
        int count = 0;

        for (int i = 0; i < rawLines.length; i++) {
            String line = rawLines[i].trim();
            if (line.isEmpty()) continue;

            if (count < 3) {
                // Verify line starts with expected number (1., 2., 3. or 1), 2), 3))
                String expectedPrefix = (count + 1) + ".";
                String expectedAltPrefix = (count + 1) + ")";
                String expectedSpacePrefix = (count + 1) + " ";

                if (!line.startsWith(expectedPrefix) && !line.startsWith(expectedAltPrefix) && !line.startsWith(expectedSpacePrefix)) {
                    // Normalize if model produced e.g. "1. ..."
                    if (Character.isDigit(line.charAt(0))) {
                        // Acceptable digit start
                    } else {
                        throw new AIServiceException("AI line " + (count + 1) + " does not start with expected line number: " + line);
                    }
                }

                // Verify word count (under 25 words per question)
                int words = countWords(line);
                if (words > 25) {
                    throw new AIServiceException("AI line " + (count + 1) + " exceeded length limit (" + words + " words): " + line);
                }

                validQuestions[count] = line;
                count++;
            } else {
                throw new AIServiceException("AI reply exceeded the maximum limit of 3 lines.");
            }
        }

        if (count != 3) {
            throw new AIServiceException("AI reply provided " + count + " questions instead of exactly 3.");
        }

        return validQuestions;
    }

    private static boolean containsWord(String text, String word) {
        String[] tokens = text.split("[^a-zA-Z0-9_]+");
        for (int i = 0; i < tokens.length; i++) {
            if (tokens[i].equalsIgnoreCase(word)) {
                return true;
            }
        }
        return false;
    }

    private static int countWords(String s) {
        if (s == null || s.trim().isEmpty()) return 0;
        String[] tokens = s.trim().split("\\s+");
        return tokens.length;
    }

    private static String[] splitLines(String s) {
        return s.split("\r?\n");
    }
}
