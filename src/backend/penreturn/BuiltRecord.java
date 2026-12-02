package penreturn;

/**
 * One record planned from a pending visit by ReturnRecord.buildRecords (spec 5.2). It has no slip
 * number, container ids, staff or counselling yet: S7/S8 pick the containers, then call
 * toReturnRecord(...). needsSharps()/needsPenBody() tell which container the record must go into.
 */
public class BuiltRecord {
    public final String reason, condition, expiry, wastage, action;
    public final int needleCount, penBodyCount;
    public final boolean needleAttached;
    /** "NEEDLE_ATTACHED" for an attached record (the caller writes one incident), else null. */
    public final String incidentType;

    BuiltRecord(String reason, String condition, String expiry, String wastage, int needleCount,
                int penBodyCount, boolean needleAttached, String action, String incidentType) {
        this.reason = reason; this.condition = condition; this.expiry = expiry; this.wastage = wastage;
        this.needleCount = needleCount; this.penBodyCount = penBodyCount;
        this.needleAttached = needleAttached; this.action = action; this.incidentType = incidentType;
    }

    /** Sharps items this record adds (loose needles, or whole pens with needle attached). */
    public int sharpsItems() { return needleCount; }
    /** Pen-body items this record adds: attached pens go in the sharps bin, so 0. */
    public int penBodyItems() { return needleAttached ? 0 : penBodyCount; }
    public boolean needsSharps() { return needleCount > 0; }
    public boolean needsPenBody() { return penBodyItems() > 0; }

    /** Container ids may be null or empty when not needed: a record that needs no bin gets N/A. */
    public ReturnRecord toReturnRecord(String slipId, String date, String staffId, String sharpsId,
                                       String penBodyId, boolean counselled, boolean aiUsed) {
        return new ReturnRecord(slipId, date, staffId, reason, condition, expiry, wastage, needleCount,
                penBodyCount, needleAttached, needsSharps() ? sharpsId : null,
                needsPenBody() ? penBodyId : null, counselled, action, aiUsed);
    }
}
