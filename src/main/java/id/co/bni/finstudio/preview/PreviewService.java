package id.co.bni.finstudio.preview;

import id.co.bni.finstudio.widget.application.WidgetDtos.WidgetResponse;
import id.co.bni.finstudio.widget.application.WidgetDtos.WidgetVersionResponse;
import id.co.bni.finstudio.widget.application.WidgetService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Setara {@code preview_widget} Python: render versi terbaru sebagai template dengan data nasabah dummy. */
@Service
public class PreviewService {

    private final WidgetService widgetService;
    private final DummyCustomerDataGenerator dummyData;
    private final TemplateRenderer renderer;

    public PreviewService(WidgetService widgetService, DummyCustomerDataGenerator dummyData,
            TemplateRenderer renderer) {
        this.widgetService = widgetService;
        this.dummyData = dummyData;
        this.renderer = renderer;
    }

    /**
     * @param queryParams query string (nilai pertama per key), meng-override data dummy
     * @param requestUrl  URL request, untuk pengganti objek {@code request} Starlette di template
     */
    public String render(String widgetId, Map<String, String> queryParams, String requestUrl) {
        WidgetResponse widget = widgetService.getWidget(widgetId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Widget not found"));
        WidgetVersionResponse version = widgetService.getLatestVersion(widgetId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Widget Version not found"));
        String html = version.htmlContent();
        if (html == null || html.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No HTML content found for this widget");
        }

        Map<String, Object> customerData = dummyData.generate();
        queryParams.forEach((key, value) -> customerData.put(key, QueryParamCoercion.coerce(value)));

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("query_params", Map.copyOf(queryParams));
        request.put("url", requestUrl);

        Map<String, Object> context = new LinkedHashMap<>();
        context.put("widget_id", widgetId);
        context.put("widget_title", widget.name());
        context.put("widget_description", widget.description());
        context.put("request", request);
        context.putAll(customerData);
        return renderer.render(html, context);
    }
}
