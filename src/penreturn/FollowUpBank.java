package penreturn;

/**
 * One question in the follow-up bank (data/followup_questions.txt), shown to patients after the check-in
 * questions and read by the pharmacist. DEFAULT entries are the built-in fallback set (can be switched
 * off, never deleted); ADDON entries are added by staff and are always appended to what the patient sees.
 *
 * File line: id|active|origin|en|bm|zh|ta   (active = Y/N, origin = DEFAULT/ADDON, pipes sanitised to '/').
 * Blank bm/zh/ta means "use English".
 */
public class FollowUpBank {
    public static final String[] LANGS = {"en", "bm", "zh", "ta"};

    public final String id;
    public boolean active;
    public final String origin;
    public final String[] text = new String[4]; // en, bm, zh, ta

    public FollowUpBank(String id, boolean active, String origin, String en, String bm, String zh, String ta) {
        this.id = id;
        this.active = active;
        this.origin = "ADDON".equals(origin) ? "ADDON" : "DEFAULT";
        String[] t = {en, bm, zh, ta};
        for (int i = 0; i < 4; i++) setText(i, t[i]);
    }

    public void setText(int langIndex, String s) {
        text[langIndex] = s == null ? "" : ClinicalValidator.sanitizePipe(s.replace("\r", " ").replace("\n", " ").trim());
    }

    public boolean isDefault() { return "DEFAULT".equals(origin); }

    /** Text in the given language code, else English. */
    public String textFor(String lang) {
        for (int i = 1; i < 4; i++) if (LANGS[i].equals(lang) && !text[i].isEmpty()) return text[i];
        return text[0];
    }

    public String toPipeString() {
        return id + "|" + (active ? "Y" : "N") + "|" + origin + "|" + text[0] + "|" + text[1] + "|" + text[2] + "|" + text[3];
    }

    /** Parses one stored line; returns null when malformed (needs id, origin and English text). */
    public static FollowUpBank fromPipe(String line) {
        String[] p = FileManager.splitPipe(line);
        if (p.length != 7 || p[0].trim().isEmpty() || p[3].trim().isEmpty()) return null;
        if (!"DEFAULT".equals(p[2]) && !"ADDON".equals(p[2])) return null;
        return new FollowUpBank(p[0].trim(), "Y".equals(p[1]), p[2], p[3], p[4], p[5], p[6]);
    }

    /** Active entries of one origin, in file order, as text for the language. */
    public static String[] activeTexts(FollowUpBank[] all, String origin, String lang) {
        int n = 0;
        String[] out = new String[all.length];
        for (int i = 0; i < all.length; i++) {
            if (all[i].active && all[i].origin.equals(origin)) out[n++] = all[i].textFor(lang);
        }
        return java.util.Arrays.copyOf(out, n);
    }

    /**
     * Asks the AI to detect the language of a staff-typed question and return it in en, bm, zh, ta (index order).
     * Throws if the AI is unavailable or its reply does not contain all four non-empty lines.
     */
    public static String[] translateAll(AIHelper ai, String question) throws AIServiceException {
        String prompt = "You translate one short question that a pharmacy asks patients. Detect the language it is written in. "
                + "Reply with EXACTLY 4 lines and nothing else, in this form:\nEN: <English>\nBM: <Bahasa Melayu>\n"
                + "ZH: <Simplified Chinese>\nTA: <Tamil>\n"
                + "Keep the meaning, plain simple words, still a question. Do not add advice or extra words."
                + "|||SYSTEM_OVERRIDE|||" + question;
        return parseTranslations(ai.ask(prompt));
    }

    static String[] parseTranslations(String reply) throws AIServiceException {
        String[] keys = {"EN:", "BM:", "ZH:", "TA:"};
        String[] out = new String[4];
        for (String raw : reply.split("\\R")) {
            String line = raw.trim().replaceFirst("^[*\\-\\s]+", "").replace("**", "");
            for (int i = 0; i < 4; i++) {
                if (line.regionMatches(true, 0, keys[i], 0, 3)) out[i] = line.substring(3).trim();
            }
        }
        for (int i = 0; i < 4; i++) {
            if (out[i] == null || out[i].isEmpty() || out[i].length() > 300) throw new AIServiceException("Translation reply was incomplete.");
        }
        return out;
    }

    /** Next free ADDON id, e.g. A4. */
    public static String nextAddonId(FollowUpBank[] all) {
        int max = 0;
        for (int i = 0; i < all.length; i++) {
            if (all[i].id.startsWith("A")) {
                try { max = Math.max(max, Integer.parseInt(all[i].id.substring(1))); } catch (NumberFormatException ignored) { }
            }
        }
        return "A" + (max + 1);
    }

    /** Seed set. The bm/zh/ta wording is machine-drafted; native-speaker review is pending. */
    public static FollowUpBank[] seed() {
        return new FollowUpBank[]{
            new FollowUpBank("D1", true, "DEFAULT",
                "Did you have any difficulty or problem using this pen?",
                "Adakah anda menghadapi sebarang kesukaran atau masalah semasa menggunakan pen ini?",
                "您使用这支笔时有没有遇到困难或问题？",
                "இந்த பேனாவைப் பயன்படுத்தும்போது உங்களுக்கு ஏதேனும் சிரமம் அல்லது பிரச்சினை இருந்ததா?"),
            new FollowUpBank("D2", true, "DEFAULT",
                "Have you had any low blood sugar or felt unwell in a way you would like the pharmacist to know about?",
                "Adakah anda pernah mengalami gula darah rendah atau berasa tidak sihat yang anda mahu ahli farmasi tahu?",
                "您有没有出现过低血糖或身体不适，想让药剂师知道？",
                "உங்களுக்கு குறைந்த இரத்த சர்க்கரை அல்லது உடல்நலக்குறைவு ஏற்பட்டதா? மருந்தாளர் அறிய வேண்டுமா?"),
            new FollowUpBank("D3", true, "DEFAULT",
                "How were the pens stored at home?",
                "Bagaimanakah pen-pen itu disimpan di rumah?",
                "这些笔在家里是怎么存放的？",
                "பேனாக்கள் வீட்டில் எப்படி சேமிக்கப்பட்டன?")
        };
    }
}
