package penreturn;

/** What completeVisit saved: the records in order, one incident per attached record, and the plan used. */
public class VisitResult {
    /** V-nnn of the visit; for a walk-in the new number, or null if it could not be numbered (the records are saved anyway). */
    public final String visitNo;
    public final ReturnRecord[] records;
    public final IncidentRecord[] incidents;
    public final VisitPlan plan;

    VisitResult(String visitNo, ReturnRecord[] records, IncidentRecord[] incidents, VisitPlan plan) {
        this.visitNo = visitNo; this.records = records; this.incidents = incidents; this.plan = plan;
    }
}
