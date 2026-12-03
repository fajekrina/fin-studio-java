package id.co.bni.finstudio.common.error;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Bentuk body error yang identik dengan FastAPI. */
public final class ErrorBodies {

    public static final String INTERNAL_SERVER_ERROR = "Internal server error";

    private ErrorBodies() {}

    /** {@code {"detail": "<pesan>"}} — setara HTTPException. */
    public static Map<String, Object> detail(String message) {
        return Map.of("detail", message);
    }

    /** {@code {"detail": [{"loc": [...], "msg": "...", "type": "..."}]}} — setara error validasi 422. */
    public static Map<String, Object> validation(List<ValidationErrorItem> items) {
        return Map.of("detail", items);
    }

    /** {@code {"error": {"message": ..., "code": ...}}} — setara ApplicationError. */
    public static Map<String, Object> application(String publicMessage, String code) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("message", publicMessage);
        error.put("code", code);
        return Map.of("error", error);
    }

    /** {@code {"error": "Internal server error"}} — exception yang tidak tertangani. */
    public static Map<String, Object> internal() {
        return Map.of("error", INTERNAL_SERVER_ERROR);
    }

    public record ValidationErrorItem(List<Object> loc, String msg, String type) {}
}
