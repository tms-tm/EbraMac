package penreturn;

/**
 * Voice I/O abstraction for the AI counselling feature.
 * Implementations may be no-op (console text only), OS-native TTS, or cloud STT.
 * Kept separate from AIHelper so the backend stays pure text.
 */
public interface VoiceService {
    /** Speak text aloud; no-op if TTS unavailable. */
    void speak(String text);

    /** Capture a short utterance and return transcribed text (empty if unavailable). */
    String listen();

    /** Whether any voice capability is available. */
    boolean isAvailable();

    /** No-op implementation used when voice is disabled or unsupported. */
    class NoOp implements VoiceService {
        public void speak(String text) { /* no-op */ }
        public String listen() { return ""; }
        public boolean isAvailable() { return false; }
    }
}
