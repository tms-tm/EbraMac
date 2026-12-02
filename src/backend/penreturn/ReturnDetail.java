package penreturn;

/** A record with its linked incidents (matched by slip id), for the detail screen (spec 5.6). */
public class ReturnDetail {
    public final ReturnRecord record;
    public final IncidentRecord[] incidents;

    ReturnDetail(ReturnRecord record, IncidentRecord[] incidents) {
        this.record = record; this.incidents = incidents;
    }

    /** All 15 fields as "name: value" lines, in file order. */
    public String[] fieldLines() {
        ReturnRecord r = record;
        return new String[]{
            "Slip ID: " + r.getSlipId(), "Date: " + r.getDate(), "Staff ID: " + r.getStaffId(), "Reason: " + r.getReason(),
            "Condition: " + r.getCondition(), "Expiry: " + r.getExpiry(), "Wastage category: " + r.getWastageCategory(),
            "Needle count: " + r.getNeedleCount(), "Pen-body count: " + r.getPenBodyCount(),
            "Needle attached: " + (r.isNeedleAttached() ? "Y" : "N"), "Sharps container: " + r.getSharpsContainerId(),
            "Pen-body container: " + r.getPenBodyContainerId(), "Counselled: " + (r.isCounselled() ? "Y" : "N"),
            "Action: " + r.getAction(), "AI used: " + (r.isAiUsed() ? "Y" : "N")
        };
    }
}
