package penreturn;

/**
 * Thrown when an error occurs while communicating with or validating responses from the AI service.
 */
public class AIServiceException extends Exception {
    public AIServiceException(String message) {
        super(message);
    }

    public AIServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
