package penreturn;

/**
 * Thrown when a safety protocol violation occurs during pen device intake or handling.
 */
public class SafetyGateException extends Exception {
    public SafetyGateException(String message) {
        super(message);
    }
}
