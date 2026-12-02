package penreturn;

/**
 * Record representing safety breaches, needle-attached returns, or clinical anomalies.
 * Enforces privacy protection by masking 12-digit NRIC-like identifiers using manual
 * character scanning loops (without regex).
 * Persisted format: incidentId|date|slipId|type|staffId|note
 */
public class IncidentRecord {
    private final String incidentId;
    private final String date;
    private final String slipId;
    private final String type; // e.g. "NEEDLE_ATTACHED", "CONTAINER_BREACH", "PATIENT_EXPOSURE"
    private final String staffId;
    private final String note;

    public IncidentRecord(String incidentId, String date, String slipId, String type,
                          String staffId, String note) {
        this.incidentId = incidentId != null ? incidentId.trim() : "";
        this.date = date != null ? date.trim() : "";
        this.slipId = slipId != null ? slipId.trim() : "";
        this.type = type != null ? type.trim() : "NEEDLE_ATTACHED";
        this.staffId = staffId != null ? staffId.trim() : "";
        // Sanitize pipe delimiters and mask any 12-digit NRIC pattern
        String sanitized = note != null ? note.replace('|', '/').replace('\r', ' ').replace('\n', ' ') : "";
        this.note = maskSensitiveNumbers(sanitized);
    }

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
                    boolean validFormat = true;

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

    /** Whether reports and KPIs count this incident: not a VOID entry, nor a needle incident of a voided record. */
    public boolean isCounted(ReturnRecord[] returns, int returnCount) {
        if ("VOID".equals(type)) return false;
        if (!"NEEDLE_ATTACHED".equals(type)) return true;
        for (int i = 0; i < returnCount; i++)
            if (returns[i] != null && returns[i].isVoided() && returns[i].getSlipId().equalsIgnoreCase(slipId)) return false;
        return true;
    }

    public static int countCounted(IncidentRecord[] incidents, int incidentCount, ReturnRecord[] returns, int returnCount) {
        int n = 0;
        for (int i = 0; i < incidentCount; i++) if (incidents[i] != null && incidents[i].isCounted(returns, returnCount)) n++;
        return n;
    }

    public String getIncidentId() { return incidentId; }
    public String getDate() { return date; }
    public String getSlipId() { return slipId; }
    public String getType() { return type; }
    public String getStaffId() { return staffId; }
    public String getNote() { return note; }

    /**
     * Serializes this record into pipe-delimited format:
     * incidentId|date|slipId|type|staffId|note
     */
    public String toPipeString() {
        return incidentId + "|" +
               date + "|" +
               slipId + "|" +
               type + "|" +
               staffId + "|" +
               note;
    }

    @Override
    public String toString() {
        return "Incident: " + incidentId + " | Slip: " + slipId + " | Type: " + type +
               " | Staff: " + staffId + " | Note: " + note;
    }
}
