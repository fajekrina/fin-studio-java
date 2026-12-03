package id.co.bni.finstudio.datapoint.application;

import static id.co.bni.finstudio.common.error.ValidationMessages.NON_EMPTY;

import id.co.bni.finstudio.datapoint.domain.ApiReference;
import id.co.bni.finstudio.datapoint.domain.DataPoint;
import id.co.bni.finstudio.datapoint.domain.HtmlReference;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Setara {@code domains/data_points/dto.py}. Input memakai {@code code}, output {@code data_point_code}. */
public final class DataPointDtos {

    private DataPointDtos() {}

    public record DataPointCreateRequest(@NotNull @Size(min = 1, message = NON_EMPTY) String code, @NotNull @Size(min = 1, message = NON_EMPTY) String name, String description,
            String category) {}

    public record DataPointResponse(String dataPointCode, String name, String description, String category,
            boolean isActive, LocalDateTime createdAt, LocalDateTime updatedAt) {

        public static DataPointResponse from(DataPoint d) {
            return new DataPointResponse(d.getDataPointCode(), d.getName(), d.getDescription(), d.getCategory(),
                    d.isActive(), d.getCreatedAt(), d.getUpdatedAt());
        }
    }

    public record ApiReferenceCreateRequest(@NotNull @Size(min = 1, message = NON_EMPTY) String dataPointCode, @NotNull @Size(min = 1, message = NON_EMPTY) String name,
            @NotNull @Size(min = 1, message = NON_EMPTY) String uri, @NotNull @Size(min = 1, message = NON_EMPTY) String responseExample, @Size(min = 1, message = NON_EMPTY) String httpMethod, String requestExample, String description) {

        /** Default pydantic {@code http_method: str = "GET"}. */
        public String httpMethodOrDefault() {
            return httpMethod == null ? "GET" : httpMethod;
        }
    }

    public record ApiReferenceResponse(String apiReferenceId, String dataPointCode, String name, String uri,
            String httpMethod, String requestExample, String responseExample, String description, boolean isActive,
            LocalDateTime createdAt, LocalDateTime updatedAt) {

        public static ApiReferenceResponse from(ApiReference r) {
            return new ApiReferenceResponse(r.getApiReferenceId(), r.getDataPointCode(), r.getName(), r.getUri(),
                    r.getHttpMethod(), r.getRequestExample(), r.getResponseExample(), r.getDescription(),
                    r.isActive(), r.getCreatedAt(), r.getUpdatedAt());
        }
    }

    public record HtmlReferenceCreateRequest(@NotNull @Size(min = 1, message = NON_EMPTY) String dataPointCode, @NotNull @Size(min = 1, message = NON_EMPTY) String name,
            @NotNull @Size(min = 1, message = NON_EMPTY) String htmlContent, String cssContent, String jsContent, String description,
            String previewImageUrl) {}

    public record HtmlReferenceResponse(String htmlReferenceId, String dataPointCode, String name, String htmlContent,
            String cssContent, String jsContent, String description, String previewImageUrl, boolean isActive,
            LocalDateTime createdAt, LocalDateTime updatedAt) {

        public static HtmlReferenceResponse from(HtmlReference r) {
            return new HtmlReferenceResponse(r.getHtmlReferenceId(), r.getDataPointCode(), r.getName(),
                    r.getHtmlContent(), r.getCssContent(), r.getJsContent(), r.getDescription(),
                    r.getPreviewImageUrl(), r.isActive(), r.getCreatedAt(), r.getUpdatedAt());
        }
    }

    /** Konteks LLM. Isi list berupa map dengan key bebas (tidak terkena SNAKE_CASE). */
    public record LlmContext(List<Map<String, Object>> dataPoints, List<Map<String, Object>> apiReferences,
            List<Map<String, Object>> htmlReferences) {}
}
