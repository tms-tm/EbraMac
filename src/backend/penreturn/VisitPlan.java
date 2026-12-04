package penreturn;

/**
 * Result of PenReturnApp.planVisit (spec 5.4): which container each record goes to and which bins
 * must be replaced first. It only describes; nothing changes until PenReturnApp.applyPlan.
 */
public class VisitPlan {
    /** One bin to seal (oldId, or null when the type had no ACTIVE bin) and its new ACTIVE replacement. */
    public static class Replacement {
        public final boolean sharps;
        public final String oldId, newId;
        public final int capacity;

        Replacement(boolean sharps, String oldId, String newId, int capacity) {
            this.sharps = sharps; this.oldId = oldId; this.newId = newId; this.capacity = capacity;
        }
    }

    /** Bin card texts (spec P5), the same on every staff screen. */
    static final String SHARPS_CARD = "SHARPS bin: loose needles and whole pens with needles attached";
    static final String PENBODY_CARD = "PEN BODY bin: pens with needles removed, bagged and dry";

    public final String date;
    /** Per record: the container id its items go to, or null when the record needs none of that kind. */
    public final String[] sharpsIds, penBodyIds;
    public final BuiltRecord[] records;
    /** In the order they must be applied. */
    public final Replacement[] replacements;

    VisitPlan(String date, BuiltRecord[] records, String[] sharpsIds, String[] penBodyIds, Replacement[] replacements) {
        this.date = date; this.records = records; this.sharpsIds = sharpsIds;
        this.penBodyIds = penBodyIds; this.replacements = replacements;
    }

    public boolean needsReplacement() { return replacements.length > 0; }
}
