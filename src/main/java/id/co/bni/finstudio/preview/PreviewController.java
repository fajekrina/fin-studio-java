package id.co.bni.finstudio.preview;

import id.co.bni.finstudio.preview.SqlPreviewService.SqlQueryResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Preview widget dan SQL preview, terdaftar di dua lokasi seperti Python:
 * publik {@code /widgets/...} dan {@code /api/widgets/...}.
 */
@RestController
public class PreviewController {

    private static final MediaType TEXT_HTML_UTF8 = MediaType.parseMediaType("text/html; charset=utf-8");

    private final PreviewService previewService;
    private final SqlPreviewService sqlPreviewService;

    public PreviewController(PreviewService previewService, SqlPreviewService sqlPreviewService) {
        this.previewService = previewService;
        this.sqlPreviewService = sqlPreviewService;
    }

    @GetMapping({"/widgets/{widgetId}/preview", "/api/widgets/{widgetId}/preview"})
    public ResponseEntity<String> preview(@PathVariable String widgetId, HttpServletRequest request) {
        Map<String, String> queryParams = new LinkedHashMap<>();
        request.getParameterMap().forEach((key, values) -> {
            if (values.length > 0) {
                // Starlette QueryParams.items() mengambil nilai terakhir untuk key berulang.
                queryParams.put(key, values[values.length - 1]);
            }
        });
        String url = request.getRequestURL()
                + (request.getQueryString() != null ? "?" + request.getQueryString() : "");
        String html = previewService.render(widgetId, queryParams, url);
        return ResponseEntity.ok().contentType(TEXT_HTML_UTF8).body(html);
    }

    @PostMapping({"/widgets/{widgetId}/sql/preview", "/api/widgets/{widgetId}/sql/preview"})
    public SqlQueryResponse sqlPreview(@PathVariable String widgetId, @RequestBody SqlQueryRequest request) {
        return sqlPreviewService.execute(widgetId, request.sql());
    }

    public record SqlQueryRequest(String sql) {}
}
