package id.co.bni.finstudio.common.error;

import id.co.bni.finstudio.common.error.ErrorBodies.ValidationErrorItem;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Menghasilkan format error FastAPI. Format default Spring ({@code timestamp}, {@code path}) tidak boleh muncul.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final Set<String> MISSING_CONSTRAINTS = Set.of("NotNull", "NotBlank", "NotEmpty");

    /** Setara {@code raise HTTPException(status, detail=...)}. */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleResponseStatus(ResponseStatusException ex) {
        String detail = ex.getReason() != null ? ex.getReason() : reasonPhrase(ex.getStatusCode());
        return ResponseEntity.status(ex.getStatusCode()).body(ErrorBodies.detail(detail));
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<Map<String, Object>> handleNotFound(Exception ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ErrorBodies.detail("Not Found"));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(ErrorBodies.detail("Method Not Allowed"));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleMediaType(HttpMediaTypeNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(ErrorBodies.detail("Unsupported Media Type"));
    }

    /** Body {@code @Valid} gagal. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleBodyValidation(MethodArgumentNotValidException ex) {
        List<ValidationErrorItem> items = new ArrayList<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            items.add(new ValidationErrorItem(
                    List.of("body", toSnakeCase(error.getField())), message(error), type(error)));
        }
        for (ObjectError error : ex.getBindingResult().getGlobalErrors()) {
            items.add(new ValidationErrorItem(List.of("body"), message(error), "value_error"));
        }
        return unprocessable(items);
    }

    /** Constraint pada parameter method (@RequestParam/@PathVariable dengan @Min, @Max, ...). */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<Map<String, Object>> handleMethodValidation(HandlerMethodValidationException ex) {
        List<ValidationErrorItem> items = new ArrayList<>();
        ex.getParameterValidationResults().forEach(result -> {
            MethodParameter parameter = result.getMethodParameter();
            String source = source(parameter);
            String name = parameterName(parameter);
            result.getResolvableErrors().forEach(error -> items.add(new ValidationErrorItem(
                    List.of(source, name),
                    error.getDefaultMessage() != null ? error.getDefaultMessage() : "Invalid value",
                    "value_error")));
        });
        return unprocessable(items);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, Object>> handleMissingParam(MissingServletRequestParameterException ex) {
        return unprocessable(List.of(
                new ValidationErrorItem(List.of("query", ex.getParameterName()), "Field required", "missing")));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        String expected = ex.getRequiredType() != null ? ex.getRequiredType().getSimpleName().toLowerCase() : "value";
        return unprocessable(List.of(new ValidationErrorItem(
                List.of(source(ex.getParameter()), ex.getName()),
                "Input should be a valid " + expected,
                "type_error")));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException ex) {
        return unprocessable(List.of(new ValidationErrorItem(List.of("body"), "JSON decode error", "json_invalid")));
    }

    @ExceptionHandler(ApplicationException.class)
    public ResponseEntity<Map<String, Object>> handleApplication(ApplicationException ex) {
        log.error("Application error code={} message={} metadata={}",
                ex.getCode(), ex.getInternalMessage(), ex.getMetadata(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorBodies.application(ex.getPublicMessage(), ex.getCode()));
    }

    /** Client SSE menutup koneksi: tidak ada yang bisa ditulis, cukup diabaikan. */
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    public void handleClientGone(AsyncRequestNotUsableException ex) {
        log.debug("Client disconnected: {}", ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ErrorBodies.internal());
    }

    private static ResponseEntity<Map<String, Object>> unprocessable(List<ValidationErrorItem> items) {
        return ResponseEntity.status(422).body(ErrorBodies.validation(items));
    }

    private static String reasonPhrase(HttpStatusCode code) {
        HttpStatus status = HttpStatus.resolve(code.value());
        return status != null ? status.getReasonPhrase() : "Error";
    }

    private static String message(ObjectError error) {
        if (isMissing(error)) {
            return "Field required";
        }
        return error.getDefaultMessage() != null ? error.getDefaultMessage() : "Invalid value";
    }

    private static String type(ObjectError error) {
        if (isMissing(error)) {
            return "missing";
        }
        // Hanya @Size(min = 1, message = NON_EMPTY) pada field teks wajib ("" ditolak); @Size lain tetap value_error.
        return ValidationMessages.NON_EMPTY.equals(error.getDefaultMessage()) ? "string_too_short" : "value_error";
    }

    private static boolean isMissing(ObjectError error) {
        return error.getCode() != null && MISSING_CONSTRAINTS.contains(error.getCode());
    }

    private static String source(MethodParameter parameter) {
        if (parameter == null) {
            return "query";
        }
        if (parameter.hasParameterAnnotation(PathVariable.class)) {
            return "path";
        }
        if (parameter.hasParameterAnnotation(RequestBody.class)) {
            return "body";
        }
        return "query";
    }

    private static String parameterName(MethodParameter parameter) {
        String name = parameter.getParameterName();
        return name != null ? name : "arg" + parameter.getParameterIndex();
    }

    static String toSnakeCase(String name) {
        return name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase();
    }
}
