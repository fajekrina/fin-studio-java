package id.co.bni.finstudio.widget.application;

import static id.co.bni.finstudio.common.error.ValidationMessages.NON_EMPTY;

import id.co.bni.finstudio.widget.domain.Widget;
import id.co.bni.finstudio.widget.domain.WidgetVersion;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Setara {@code domains/widgets/dto.py}. Urutan field mengikuti urutan pydantic (urutan key JSON). */
public final class WidgetDtos {

    private WidgetDtos() {}

    public record PaginatedResponse<T>(List<T> items, long total, int page, int pageSize, long totalPages) {}

    public record WidgetResponse(String widgetId, String userId, String name, String description, String status,
            String currentVersionId, LocalDateTime createdAt, LocalDateTime updatedAt) {

        public static WidgetResponse from(Widget w) {
            return new WidgetResponse(w.getWidgetId(), w.getUserId(), w.getName(), w.getDescription(), w.getStatus(),
                    w.getCurrentVersionId(), w.getCreatedAt(), w.getUpdatedAt());
        }
    }

    /** Field null = tidak diubah. */
    public record WidgetUpdateRequest(@Size(min = 1, message = NON_EMPTY) String name, String description, @Size(min = 1, message = NON_EMPTY) String status) {

        public static WidgetUpdateRequest status(String status) {
            return new WidgetUpdateRequest(null, null, status);
        }
    }

    /** {@code version_number} terisi = mode update versi yang ada; null = buat versi baru. */
    public record WidgetVersionRequest(@NotNull @Size(min = 1, message = NON_EMPTY) String htmlContent, Map<String, Object> cardContent, String rulesSql,
            String chatMessageId, List<String> dataPointCodes, Integer versionNumber) {}

    public record WidgetVersionResponse(String versionId, String widgetId, int versionNumber, String htmlContent,
            Map<String, Object> cardContent, String rulesSql, String chatMessageId, String createdByUserId,
            LocalDateTime createdAt) {

        public static WidgetVersionResponse from(WidgetVersion v, Map<String, Object> cardContent) {
            return new WidgetVersionResponse(v.getVersionId(), v.getWidgetId(), v.getVersionNumber(),
                    v.getHtmlContent(), cardContent, v.getRulesSql(), v.getChatMessageId(), v.getCreatedByUserId(),
                    v.getCreatedAt());
        }
    }
}
