package penreturn;

/**
 * The pharmacist's hand-ticked safety checks (spec P3). Never ticked by voice.
 * Which ticks a visit needs depends on its records: see required(...).
 */
public class SafetyChecks {
    /** Needles removed from the pens. */
    public boolean needlesRemoved;
    /** Needles (loose or removed) put in the rigid sharps container. */
    public boolean needlesInSharps;
    /** Pen bodies bagged and dry. */
    public boolean penBodiesBagged;
    /** Attached-needle pens: the whole pen put in the rigid sharps container. */
    public boolean wholePenInSharps;
    /** Pharmacist visual inspection (always needed). */
    public boolean visualInspection;

    /** True in each field the visit needs: normal pens need the first three, needle-only needs needlesInSharps, attached pens need wholePenInSharps. */
    public static SafetyChecks required(BuiltRecord[] records) {
        SafetyChecks r = new SafetyChecks();
        r.visualInspection = true;
        for (int i = 0; i < records.length; i++) {
            BuiltRecord b = records[i];
            if (b.needleAttached) {
                r.wholePenInSharps = true;
            } else {
                if (b.needsPenBody()) { r.needlesRemoved = true; r.penBodiesBagged = true; r.needlesInSharps = true; }
                if (b.needsSharps()) r.needlesInSharps = true;
            }
        }
        return r;
    }

    /** Plain words for the first required tick that is missing, or null when all are ticked. */
    public String firstMissing(SafetyChecks need) {
        if (need.needlesRemoved && !needlesRemoved) return "Tick: needles removed from the pens.";
        if (need.needlesInSharps && !needlesInSharps) return "Tick: needles put in the rigid sharps container.";
        if (need.penBodiesBagged && !penBodiesBagged) return "Tick: pen bodies bagged and dry.";
        if (need.wholePenInSharps && !wholePenInSharps) return "Tick: whole pen with needle put in the rigid sharps container.";
        if (need.visualInspection && !visualInspection) return "Tick: pharmacist visual inspection done.";
        return null;
    }
}
