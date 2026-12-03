package id.co.bni.finstudio.common.error;

/**
 * Exception yang membawa nama tipe error setara Python (mis. {@code ValueError}, {@code RateLimitError}),
 * dipakai pada event error SSE {@code {"error": ..., "type": ...}} agar frontend melihat tipe yang sama.
 */
public class TypedException extends RuntimeException {

    private final String errorType;

    public TypedException(String errorType, String message) {
        super(message);
        this.errorType = errorType;
    }

    public TypedException(String errorType, String message, Throwable cause) {
        super(message, cause);
        this.errorType = errorType;
    }

    public String errorType() {
        return errorType;
    }

    /** Nama tipe untuk event error: tipe Python bila ada, selain itu nama class Java. */
    public static String typeOf(Throwable e) {
        return e instanceof TypedException typed ? typed.errorType() : e.getClass().getSimpleName();
    }
}
