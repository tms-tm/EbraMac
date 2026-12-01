package penreturn;

/**
 * A patient's self check-in, submitted from the patient web app (PWA) before
 * they reach the pharmacy counter. Staff see it on the "Patient check-ins"
 * dashboard and turn it into a full return with one click.
 *
 * Stored in data/patient_checkins.txt (13 pipe-delimited fields):
 * checkInId|timestamp|name|nric|reason|penCount|condition|expiry|needlesRemoved|language|note|status|slipId
 *
 * needlesRemoved is YES, NO or UNSURE. status is WAITING, DONE or CANCELLED.
 *
 * An optional 14th field holds the follow-up questions (see encodeQa): "-" or
 * qasrc;rec;rec... where rec = question,answer,staffAnswer,editedBy,editedAt and every
 * piece is URL-encoded, so no pipe, newline, comma or semicolon can come from patient text.
 * Old 13-field lines still load (no follow-ups).
 */
public class PatientCheckIn {
    private final String checkInId;
    private final String timestamp;
    private final String name;
    private final String nric;
    private final String reason;
    private final int penCount;
    private final String condition;
    private final String expiry;
    private final String needlesRemoved;
    private final String language;
    private final String note;
    private String status;
    private String slipId;
    private String qaSrc = "none";
    private FollowUp[] followUps = new FollowUp[0];

    /** One follow-up question, the patient's original answer and the staff correction (empty if none). */
    public static class FollowUp {
        public final String question, answer;
        public String staffAnswer, editedBy, editedAt;

        public FollowUp(String question, String answer, String staffAnswer, String editedBy, String editedAt) {
            this.question = nz(question);
            this.answer = nz(answer);
            this.staffAnswer = nz(staffAnswer);
            this.editedBy = nz(editedBy);
            this.editedAt = nz(editedAt);
        }
        private static String nz(String s) { return s == null ? "" : s; }
    }

    public PatientCheckIn(String checkInId, String timestamp, String name, String nric, String reason,
                          int penCount, String condition, String expiry, String needlesRemoved,
                          String language, String note, String status, String slipId) {
        this.checkInId = checkInId;
        this.timestamp = timestamp;
        this.name = clean(name);
        this.nric = clean(nric);
        this.reason = clean(reason);
        this.penCount = penCount;
        this.condition = clean(condition);
        this.expiry = clean(expiry);
        this.needlesRemoved = clean(needlesRemoved);
        this.language = clean(language);
        this.note = clean(note);
        this.status = clean(status);
        this.slipId = clean(slipId);
    }

    private static String clean(String s) {
        if (s == null || s.trim().isEmpty()) return "-";
        return ClinicalValidator.sanitizePipe(s.replace("\r", " ").replace("\n", " ").trim());
    }

    /**
     * Normalises a Malaysian NRIC to the 000000-00-0000 form.
     * Returns null when the input does not contain exactly 12 digits.
     */
    public static String normaliseNric(String raw) {
        if (raw == null) return null;
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= '0' && c <= '9') digits.append(c);
            else if (c != '-' && c != ' ') return null;
        }
        if (digits.length() != 12) return null;
        String d = digits.toString();
        return d.substring(0, 6) + "-" + d.substring(6, 8) + "-" + d.substring(8);
    }

    /** NRIC with only the last 4 digits visible, for lists on a shared screen. */
    public String getMaskedNric() {
        if (nric.length() < 4) return nric;
        return "******-**-" + nric.substring(nric.length() - 4);
    }

    public boolean isWaiting() { return "WAITING".equals(status); }

    public void markDone(String slip) {
        this.status = "DONE";
        this.slipId = clean(slip);
    }

    public void markCancelled() { this.status = "CANCELLED"; }

    public String getCheckInId() { return checkInId; }
    public String getTimestamp() { return timestamp; }
    public String getName() { return name; }
    public String getNric() { return nric; }
    public String getReason() { return reason; }
    public int getPenCount() { return penCount; }
    public String getCondition() { return condition; }
    public String getExpiry() { return expiry; }
    public String getNeedlesRemoved() { return needlesRemoved; }
    public String getLanguage() { return language; }
    public String getNote() { return note; }
    public String getStatus() { return status; }
    public String getSlipId() { return slipId; }

    public String getQaSrc() { return qaSrc; }
    public FollowUp[] getFollowUps() { return followUps; }

    public void setFollowUps(String src, FollowUp[] qa) {
        this.qaSrc = ("ai".equals(src) || "fixed".equals(src)) ? src : "none";
        this.followUps = qa == null ? new FollowUp[0] : qa;
    }

    private static String enc(String s) {
        try { return java.net.URLEncoder.encode(s, "UTF-8"); } catch (java.io.UnsupportedEncodingException e) { return ""; }
    }

    private static String dec(String s) {
        try { return java.net.URLDecoder.decode(s, "UTF-8"); } catch (Exception e) { return ""; }
    }

    static String encodeQa(String src, FollowUp[] qa) {
        if (qa.length == 0) return "-";
        StringBuilder sb = new StringBuilder(src);
        for (int i = 0; i < qa.length; i++) {
            sb.append(';').append(enc(qa[i].question)).append(',').append(enc(qa[i].answer)).append(',')
              .append(enc(qa[i].staffAnswer)).append(',').append(enc(qa[i].editedBy)).append(',').append(enc(qa[i].editedAt));
        }
        return sb.toString();
    }

    static void decodeQa(PatientCheckIn c, String field) {
        if (field == null || field.equals("-") || field.isEmpty()) return;
        String[] recs = field.split(";", -1);
        FollowUp[] list = new FollowUp[recs.length]; // plain array + counter, no Collections
        int count = 0;
        for (int i = 1; i < recs.length; i++) {
            String[] f = recs[i].split(",", -1);
            if (f.length != 5) continue;
            list[count++] = new FollowUp(dec(f[0]), dec(f[1]), dec(f[2]), dec(f[3]), dec(f[4]));
        }
        c.setFollowUps(recs[0], java.util.Arrays.copyOf(list, count));
    }

    public String toPipeString() {
        return checkInId + "|" + timestamp + "|" + name + "|" + nric + "|" + reason + "|" + penCount + "|"
                + condition + "|" + expiry + "|" + needlesRemoved + "|" + language + "|" + note + "|"
                + status + "|" + slipId + "|" + encodeQa(qaSrc, followUps);
    }

    /** Parses one stored line; returns null for malformed lines. */
    public static PatientCheckIn fromPipe(String line) {
        String[] p = FileManager.splitPipe(line);
        if (p.length != 13 && p.length != 14) return null;
        int pens;
        try {
            pens = Integer.parseInt(p[5].trim());
        } catch (NumberFormatException e) {
            return null;
        }
        PatientCheckIn c = new PatientCheckIn(p[0], p[1], p[2], p[3], p[4], pens, p[6], p[7], p[8], p[9], p[10], p[11], p[12]);
        if (p.length == 14) decodeQa(c, p[13]);
        return c;
    }

    @Override
    public String toString() {
        return checkInId + " " + name + " (" + getMaskedNric() + ") " + reason + " x" + penCount + " [" + status + "]";
    }
}
