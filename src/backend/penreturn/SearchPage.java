package penreturn;

/** One page (up to 10 rows, newest first) of search results for the returns search (spec 5.6). */
public class SearchPage {
    public static final int PAGE_SIZE = 10;
    public static final String NONE = "No returns found.";

    public final ReturnRecord[] rows;
    public final int page;       // 0-based
    public final int pageCount;  // 0 when nothing matched
    public final int total;
    /** NONE when no row matched, else "". */
    public final String message;

    SearchPage(ReturnRecord[] rows, int page, int pageCount, int total) {
        this.rows = rows; this.page = page; this.pageCount = pageCount; this.total = total;
        this.message = total == 0 ? NONE : "";
    }

    /** One table line: slip, date, reason, condition, expiry, counts, Voided label. */
    public static String rowText(ReturnRecord r) {
        return r.getSlipId() + " | " + r.getDate() + " | " + r.getReason() + " | " + r.getCondition() + " | " + r.getExpiry()
                + " | pens " + r.getPenBodyCount() + ", needles " + r.getNeedleCount() + (r.isVoided() ? " | Voided" : "");
    }
}
