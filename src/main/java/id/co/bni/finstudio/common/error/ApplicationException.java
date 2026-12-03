package id.co.bni.finstudio.common.error;

import java.util.Map;

/**
 * Setara {@code common/errors.py} (ApplicationError). Dikembalikan sebagai
 * 500 {@code {"error": {"message": publicMessage, "code": code}}}; internalMessage hanya ke log.
 */
public class ApplicationException extends RuntimeException {

    private final String code;
    private final String publicMessage;
    private final Map<String, Object> metadata;

    public ApplicationException(String code, String internalMessage, String publicMessage) {
        this(code, internalMessage, publicMessage, Map.of());
    }

    public ApplicationException(
            String code, String internalMessage, String publicMessage, Map<String, Object> metadata) {
        super(internalMessage);
        this.code = code;
        this.publicMessage = publicMessage;
        this.metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
    }

    public String getCode() {
        return code;
    }

    public String getInternalMessage() {
        return getMessage();
    }

    public String getPublicMessage() {
        return publicMessage;
    }

    public Map<String, Object> getMetadata() {
        return metadata;
    }
}
