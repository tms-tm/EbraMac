package penreturn;

/**
 * Thrown when input is bad or an action is not allowed: nothing is changed and the message is
 * plain words that can be shown on the screen. The code lets the web frontend react:
 * "validation" (default), "full" (too many pending visits), "server" (a save failed).
 */
public class ValidationException extends Exception {
    private final String code;

    public ValidationException(String message) {
        this("validation", message);
    }

    public ValidationException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
