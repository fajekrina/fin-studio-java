package id.co.bni.finstudio.widget.web;

import id.co.bni.finstudio.common.web.CurrentUser;
import id.co.bni.finstudio.widget.application.WidgetDtos.PaginatedResponse;
import id.co.bni.finstudio.widget.application.WidgetDtos.WidgetResponse;
import id.co.bni.finstudio.widget.application.WidgetDtos.WidgetUpdateRequest;
import id.co.bni.finstudio.widget.application.WidgetDtos.WidgetVersionRequest;
import id.co.bni.finstudio.widget.application.WidgetDtos.WidgetVersionResponse;
import id.co.bni.finstudio.widget.application.WidgetService;
import id.co.bni.finstudio.widget.domain.Widget;
import jakarta.validation.Valid;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Setara {@code http_app/routes/api/widgets.py} (preview & SQL preview ada di paket preview). */
@RestController
@RequestMapping("/api/widgets")
public class WidgetController {

    private static final Logger log = LoggerFactory.getLogger(WidgetController.class);

    private final WidgetService service;
    private final CurrentUser currentUser;

    public WidgetController(WidgetService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping({"", "/"})
    public PaginatedResponse<WidgetResponse> list(
            @RequestParam(name = "status_filter", required = false) String statusFilter,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        if (page < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be >= 1");
        }
        if (pageSize < 1 || pageSize > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page size must be between 1 and 100");
        }
        return service.getUserWidgetsPaginated(currentUser.id(), statusFilter, page, pageSize);
    }

    @GetMapping("/{widgetId}")
    public WidgetResponse get(@PathVariable String widgetId) {
        return service.getWidget(widgetId).orElseThrow(WidgetController::widgetNotFound);
    }

    @PatchMapping("/{widgetId}")
    public WidgetResponse update(@PathVariable String widgetId, @Valid @RequestBody WidgetUpdateRequest request) {
        return service.updateWidget(widgetId, request).orElseThrow(WidgetController::widgetNotFound);
    }

    /** Soft delete: status = deleted, response berisi widget. */
    @DeleteMapping("/{widgetId}")
    public WidgetResponse delete(@PathVariable String widgetId) {
        return service.updateWidget(widgetId, WidgetUpdateRequest.status(Widget.STATUS_DELETED))
                .orElseThrow(WidgetController::widgetNotFound);
    }

    @PostMapping("/{widgetId}/archive")
    public WidgetResponse archive(@PathVariable String widgetId) {
        return service.updateWidget(widgetId, WidgetUpdateRequest.status(Widget.STATUS_ARCHIVED))
                .orElseThrow(WidgetController::widgetNotFound);
    }

    @PostMapping("/{widgetId}/versions")
    @ResponseStatus(HttpStatus.CREATED)
    public WidgetVersionResponse createVersion(@PathVariable String widgetId,
            @Valid @RequestBody WidgetVersionRequest request) {
        String userId = currentUser.id();
        if (service.getWidget(widgetId).isEmpty()) {
            log.error("[create_version] Widget {} not found. All widgets for user {}: {}", widgetId, userId,
                    service.getUserWidgets(userId, null).stream().map(WidgetResponse::widgetId).toList());
            throw widgetNotFound();
        }
        return service.createVersion(widgetId, userId, request);
    }

    @GetMapping("/{widgetId}/versions")
    public List<WidgetVersionResponse> listVersions(@PathVariable String widgetId) {
        return service.getWidgetVersions(widgetId);
    }

    @GetMapping("/{widgetId}/versions/{versionId}")
    public WidgetVersionResponse getVersion(@PathVariable String widgetId, @PathVariable String versionId) {
        return service.getVersion(versionId)
                .filter(v -> v.widgetId().equals(widgetId))
                .orElseThrow(WidgetController::versionNotFound);
    }

    @GetMapping("/{widgetId}/versions/{versionId}/data-points")
    public List<String> getVersionDataPoints(@PathVariable String widgetId, @PathVariable String versionId) {
        service.getVersion(versionId)
                .filter(v -> v.widgetId().equals(widgetId))
                .orElseThrow(WidgetController::versionNotFound);
        return service.getVersionDataPoints(versionId);
    }

    private static ResponseStatusException widgetNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Widget not found");
    }

    private static ResponseStatusException versionNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Version not found");
    }
}
