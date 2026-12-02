package penreturn;

/**
 * Immutable record representing an individual patient pen return transaction.
 *
 * Persisted format (15 pipe-delimited fields):
 * slipId|date|staffId|reason|condition|expiry|wastageCategory|needleCount|penBodyCount|needleAttached(Y/N)|sharpsContainerId|penBodyContainerId|counselled(Y/N)|action|aiUsed(Y/N)
 */
public class ReturnRecord {
    private final String slipId;
    private final String date;
    private final String staffId;
    private final String reason;
    private final String condition;
    private final String expiry;
    private final String wastageCategory;
    private final int needleCount;
    private final int penBodyCount;
    private final boolean needleAttached;
    private final String sharpsContainerId;
    private final String penBodyContainerId;
    private final boolean counselled;
    private final String action;
    private final boolean aiUsed;

    /**
     * Primary constructor specifying all 15 attributes explicitly.
     */
    public ReturnRecord(String slipId, String date, String staffId, String reason,
                        String condition, String expiry, String wastageCategory,
                        int needleCount, int penBodyCount,
                        boolean needleAttached, String sharpsContainerId, String penBodyContainerId,
                        boolean counselled, String action, boolean aiUsed) {
        this.slipId = slipId != null ? slipId.trim() : "";
        this.date = date != null ? date.trim() : "";
        this.staffId = staffId != null ? staffId.trim() : "";
        this.reason = reason != null ? reason.trim().toUpperCase() : "OTHER";
        this.condition = condition != null ? condition.trim().toUpperCase() : "PARTIAL";
        this.expiry = expiry != null ? expiry.trim().toUpperCase() : "UNKNOWN";
        this.wastageCategory = (wastageCategory != null && !wastageCategory.trim().isEmpty())
                ? wastageCategory.trim().toUpperCase() : computeWastageCategory(this.condition, this.expiry);
        this.needleCount = needleCount;
        this.penBodyCount = penBodyCount;
        this.needleAttached = needleAttached;
        this.sharpsContainerId = (sharpsContainerId != null && !sharpsContainerId.trim().isEmpty()) ? sharpsContainerId.trim() : "N/A";
        this.penBodyContainerId = (penBodyContainerId != null && !penBodyContainerId.trim().isEmpty()) ? penBodyContainerId.trim() : "N/A";
        this.counselled = counselled;
        this.action = action != null ? action.trim() : "DISPOSED";
        this.aiUsed = aiUsed;
    }

    /**
     * Overload that automatically computes wastageCategory from condition and expiry.
     */
    public ReturnRecord(String slipId, String date, String staffId, String reason,
                        String condition, String expiry,
                        int needleCount, int penBodyCount,
                        boolean needleAttached, String sharpsContainerId, String penBodyContainerId,
                        boolean counselled, String action, boolean aiUsed) {
        this(slipId, date, staffId, reason, condition, expiry,
                computeWastageCategory(condition, expiry),
                needleCount, penBodyCount, needleAttached,
                sharpsContainerId, penBodyContainerId, counselled, action, aiUsed);
    }

    /**
     * Computes the pharmaceutical wastage category deterministically according to clinical business rules:
     * - EMPTY -> UNAVOIDABLE (Completed dose course)
     * - PARTIAL or UNOPENED, UNEXPIRED -> PREVENTABLE (Premature cessation / switch)
     * - PARTIAL or UNOPENED, EXPIRED -> EXPIRED_UNUSED (Over-ordering / supply expiration)
     * - Expiry UNKNOWN with PARTIAL or UNOPENED -> PREVENTABLE (REVIEW) (Missing expiry label)
     *
     * @param condition Device fill state (EMPTY, PARTIAL, UNOPENED)
     * @param expiry    Expiry status (UNEXPIRED, EXPIRED, UNKNOWN)
     * @return Deterministic wastage category
     */
    public static String computeWastageCategory(String condition, String expiry) {
        String cond = condition != null ? condition.trim().toUpperCase() : "UNKNOWN";
        String exp = expiry != null ? expiry.trim().toUpperCase() : "UNKNOWN";

        if ("EMPTY".equals(cond)) {
            return "UNAVOIDABLE";
        }
        if ("PARTIAL".equals(cond) || "UNOPENED".equals(cond)) {
            if ("UNEXPIRED".equals(exp)) {
                return "PREVENTABLE";
            } else if ("EXPIRED".equals(exp)) {
                return "EXPIRED_UNUSED";
            } else {
                return "PREVENTABLE (REVIEW)";
            }
        }
        return "OTHER";
    }

    /**
     * Plans the records for a pending visit (spec 5.2): one per group (Normal, or Attached when the
     * needle answer is YES; UNSURE counts as Normal), then loose needles go on the first record
     * without attached needles, else a needle-only record is added last. Runs requireCompletable
     * first, so a bad visit throws and nothing is built. Slip ids, containers and saving are the
     * caller's job (see BuiltRecord).
     */
    public static BuiltRecord[] buildRecords(PendingReturn visit, java.time.LocalDate today) throws ValidationException {
        visit.requireCompletable(today);
        int loose = visit.getLooseNeedles();
        BuiltRecord[] out = new BuiltRecord[visit.getGroupCount() + 1];
        int n = 0;
        boolean placed = loose == 0;
        for (int i = 0; i < visit.getGroupCount(); i++) {
            PendingReturn.Group g = visit.getGroup(i);
            String status = g.expiryStatus(today);
            String wastage = computeWastageCategory(g.condition, status);
            if ("YES".equals(g.needle)) {
                out[n++] = new BuiltRecord(g.reason, g.condition, status, wastage, g.penCount, g.penCount,
                        true, "BIOHAZARD_WHOLE_PEN_SHARPS", "NEEDLE_ATTACHED");
            } else {
                int needles = placed ? 0 : loose;
                placed = true;
                out[n++] = new BuiltRecord(g.reason, g.condition, status, wastage, needles, g.penCount,
                        false, "RECYCLED_POLYMER_STREAM", null);
            }
        }
        if (!placed) {
            out[n++] = new BuiltRecord("N/A", "N/A", "N/A", "UNAVOIDABLE", loose, 0, false, "SHARPS_ONLY", null);
        }
        BuiltRecord[] exact = new BuiltRecord[n];
        for (int i = 0; i < n; i++) exact[i] = out[i];
        return exact;
    }

    public String getSlipId() { return slipId; }
    public String getDate() { return date; }
    public String getStaffId() { return staffId; }
    public String getReason() { return reason; }
    public String getCondition() { return condition; }
    public String getExpiry() { return expiry; }
    public String getWastageCategory() { return wastageCategory; }
    public int getNeedleCount() { return needleCount; }
    public int getPenBodyCount() { return penBodyCount; }
    public boolean isNeedleAttached() { return needleAttached; }
    public String getSharpsContainerId() { return sharpsContainerId; }
    public String getPenBodyContainerId() { return penBodyContainerId; }
    public boolean isCounselled() { return counselled; }
    public String getAction() { return action; }
    public boolean isAiUsed() { return aiUsed; }
    public boolean isVoided() { return "VOIDED".equals(action); }

    /** A copy with action VOIDED; every other field is kept. */
    public ReturnRecord voided() {
        return new ReturnRecord(slipId, date, staffId, reason, condition, expiry, wastageCategory, needleCount, penBodyCount,
                needleAttached, sharpsContainerId, penBodyContainerId, counselled, "VOIDED", aiUsed);
    }

    /** Sharps items this record put in its sharps bin (spec table 5.2): the needle count. */
    public int sharpsItems() { return needleCount; }
    /** Pen-body items this record put in its pen-body bin: 0 when the pens went whole into sharps. */
    public int penBodyItems() { return needleAttached ? 0 : penBodyCount; }

    /**
     * Serializes this record into 15 pipe-delimited tokens.
     */
    public String toPipeString() {
        return slipId + "|" +
               date + "|" +
               staffId + "|" +
               reason + "|" +
               condition + "|" +
               expiry + "|" +
               wastageCategory + "|" +
               needleCount + "|" +
               penBodyCount + "|" +
               (needleAttached ? "Y" : "N") + "|" +
               sharpsContainerId + "|" +
               penBodyContainerId + "|" +
               (counselled ? "Y" : "N") + "|" +
               action + "|" +
               (aiUsed ? "Y" : "N");
    }

    @Override
    public String toString() {
        return "Slip: " + slipId + " | Date: " + date + " | Reason: " + reason +
               " | Cond: " + condition + " | Exp: " + expiry + " | Wastage: " + wastageCategory +
               " | Pens: " + penBodyCount + " | Needles: " + needleCount + " | Attached: " + (needleAttached ? "Y" : "N");
    }
}
