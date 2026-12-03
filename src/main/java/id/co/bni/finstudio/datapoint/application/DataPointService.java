package id.co.bni.finstudio.datapoint.application;

import id.co.bni.finstudio.common.id.UlidGenerator;
import id.co.bni.finstudio.datapoint.application.DataPointDtos.ApiReferenceCreateRequest;
import id.co.bni.finstudio.datapoint.application.DataPointDtos.ApiReferenceResponse;
import id.co.bni.finstudio.datapoint.application.DataPointDtos.DataPointCreateRequest;
import id.co.bni.finstudio.datapoint.application.DataPointDtos.DataPointResponse;
import id.co.bni.finstudio.datapoint.application.DataPointDtos.HtmlReferenceCreateRequest;
import id.co.bni.finstudio.datapoint.application.DataPointDtos.HtmlReferenceResponse;
import id.co.bni.finstudio.datapoint.application.DataPointDtos.LlmContext;
import id.co.bni.finstudio.datapoint.domain.ApiReference;
import id.co.bni.finstudio.datapoint.domain.ApiReferenceRepository;
import id.co.bni.finstudio.datapoint.domain.DataPoint;
import id.co.bni.finstudio.datapoint.domain.DataPointRepository;
import id.co.bni.finstudio.datapoint.domain.HtmlReference;
import id.co.bni.finstudio.datapoint.domain.HtmlReferenceRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Setara {@code domains/data_points/_service.py}. */
@Service
public class DataPointService {

    private static final Logger log = LoggerFactory.getLogger(DataPointService.class);

    private final DataPointRepository dataPoints;
    private final ApiReferenceRepository apiReferences;
    private final HtmlReferenceRepository htmlReferences;

    public DataPointService(DataPointRepository dataPoints, ApiReferenceRepository apiReferences,
            HtmlReferenceRepository htmlReferences) {
        this.dataPoints = dataPoints;
        this.apiReferences = apiReferences;
        this.htmlReferences = htmlReferences;
    }

    /** Kode duplikat gagal di constraint PK, sama seperti Python (berakhir 500 generik). */
    @Transactional
    public DataPointResponse createDataPoint(DataPointCreateRequest request) {
        DataPoint dataPoint = new DataPoint(request.code(), request.name(), request.description(), request.category());
        return DataPointResponse.from(dataPoints.saveAndFlush(dataPoint));
    }

    @Transactional(readOnly = true)
    public Optional<DataPointResponse> getDataPoint(String code) {
        return dataPoints.findById(code).map(DataPointResponse::from);
    }

    @Transactional(readOnly = true)
    public List<DataPointResponse> listDataPoints(String category, boolean isActive) {
        List<DataPoint> result = (category == null || category.isEmpty())
                ? dataPoints.findByActiveOrderByNameAsc(isActive)
                : dataPoints.findByActiveAndCategoryOrderByNameAsc(isActive, category);
        return result.stream().map(DataPointResponse::from).toList();
    }

    @Transactional
    public ApiReferenceResponse createApiReference(ApiReferenceCreateRequest request) {
        ApiReference reference = new ApiReference(UlidGenerator.newId(), request.dataPointCode(), request.name(),
                request.uri(), request.httpMethodOrDefault(), request.requestExample(), request.responseExample(),
                request.description());
        return ApiReferenceResponse.from(apiReferences.saveAndFlush(reference));
    }

    @Transactional(readOnly = true)
    public List<ApiReferenceResponse> getApiReferences(String dataPointCode, boolean isActive) {
        return apiReferences.findByDataPointCodeAndActiveOrderByNameAsc(dataPointCode, isActive).stream()
                .map(ApiReferenceResponse::from).toList();
    }

    @Transactional
    public HtmlReferenceResponse createHtmlReference(HtmlReferenceCreateRequest request) {
        HtmlReference reference = new HtmlReference(UlidGenerator.newId(), request.dataPointCode(), request.name(),
                request.htmlContent(), request.cssContent(), request.jsContent(), request.description(),
                request.previewImageUrl());
        return HtmlReferenceResponse.from(htmlReferences.saveAndFlush(reference));
    }

    @Transactional(readOnly = true)
    public List<HtmlReferenceResponse> getHtmlReferences(String dataPointCode, boolean isActive) {
        return htmlReferences.findByDataPointCodeAndActiveOrderByNameAsc(dataPointCode, isActive).stream()
                .map(HtmlReferenceResponse::from).toList();
    }

    /**
     * Konteks LLM untuk kode yang di-mention: 3 query batch, urutan mengikuti input,
     * kode yang tidak ada/tidak aktif dilewati dengan log warning.
     */
    @Transactional(readOnly = true)
    public LlmContext getContextForMentions(List<String> mentionedCodes) {
        if (mentionedCodes == null || mentionedCodes.isEmpty()) {
            return new LlmContext(List.of(), List.of(), List.of());
        }
        Map<String, DataPoint> dataPointsByCode = dataPoints.findByDataPointCodeIn(mentionedCodes).stream()
                .collect(Collectors.toMap(DataPoint::getDataPointCode, Function.identity()));
        Map<String, List<ApiReference>> apiByCode = apiReferences
                .findByDataPointCodeInAndActiveOrderByNameAsc(mentionedCodes, true).stream()
                .collect(Collectors.groupingBy(ApiReference::getDataPointCode, LinkedHashMap::new, Collectors.toList()));
        Map<String, List<HtmlReference>> htmlByCode = htmlReferences
                .findByDataPointCodeInAndActiveOrderByNameAsc(mentionedCodes, true).stream()
                .collect(Collectors.groupingBy(HtmlReference::getDataPointCode, LinkedHashMap::new, Collectors.toList()));

        List<Map<String, Object>> dataPointItems = new ArrayList<>();
        List<Map<String, Object>> apiItems = new ArrayList<>();
        List<Map<String, Object>> htmlItems = new ArrayList<>();
        for (String code : mentionedCodes) {
            DataPoint dataPoint = dataPointsByCode.get(code);
            if (dataPoint == null || !dataPoint.isActive()) {
                log.warn("Data point '{}' not found or inactive", code);
                continue;
            }
            Map<String, Object> dp = new LinkedHashMap<>();
            dp.put("code", dataPoint.getDataPointCode());
            dp.put("name", dataPoint.getName());
            dp.put("description", dataPoint.getDescription());
            dp.put("category", dataPoint.getCategory());
            dataPointItems.add(dp);

            for (ApiReference ref : apiByCode.getOrDefault(code, List.of())) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", ref.getApiReferenceId());
                item.put("data_point", code);
                item.put("name", ref.getName());
                item.put("method", ref.getHttpMethod());
                item.put("uri", ref.getUri());
                item.put("request_example", ref.getRequestExample());
                item.put("response_example", ref.getResponseExample());
                item.put("description", ref.getDescription());
                apiItems.add(item);
            }
            for (HtmlReference ref : htmlByCode.getOrDefault(code, List.of())) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", ref.getHtmlReferenceId());
                item.put("data_point", code);
                item.put("name", ref.getName());
                item.put("html", ref.getHtmlContent());
                item.put("css", ref.getCssContent());
                item.put("js", ref.getJsContent());
                item.put("description", ref.getDescription());
                item.put("preview_url", ref.getPreviewImageUrl());
                htmlItems.add(item);
            }
        }
        log.info("Context built for LLM: codes={} data_points={} api_references={} html_references={}",
                mentionedCodes, dataPointItems.size(), apiItems.size(), htmlItems.size());
        return new LlmContext(dataPointItems, apiItems, htmlItems);
    }
}
