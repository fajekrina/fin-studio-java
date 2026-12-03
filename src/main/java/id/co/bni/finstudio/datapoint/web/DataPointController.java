package id.co.bni.finstudio.datapoint.web;

import id.co.bni.finstudio.datapoint.application.DataPointDtos.ApiReferenceCreateRequest;
import id.co.bni.finstudio.datapoint.application.DataPointDtos.ApiReferenceResponse;
import id.co.bni.finstudio.datapoint.application.DataPointDtos.DataPointCreateRequest;
import id.co.bni.finstudio.datapoint.application.DataPointDtos.DataPointResponse;
import id.co.bni.finstudio.datapoint.application.DataPointDtos.HtmlReferenceCreateRequest;
import id.co.bni.finstudio.datapoint.application.DataPointDtos.HtmlReferenceResponse;
import id.co.bni.finstudio.datapoint.application.DataPointDtos.LlmContext;
import id.co.bni.finstudio.datapoint.application.DataPointService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Setara {@code http_app/routes/api/data_points.py}. Path dengan dan tanpa trailing slash. */
@RestController
@RequestMapping("/api/data-points")
public class DataPointController {

    private static final String NOT_FOUND = "Data point not found";

    private final DataPointService service;

    public DataPointController(DataPointService service) {
        this.service = service;
    }

    @PostMapping({"", "/"})
    @ResponseStatus(HttpStatus.CREATED)
    public DataPointResponse create(@Valid @RequestBody DataPointCreateRequest request) {
        return service.createDataPoint(request);
    }

    @GetMapping({"", "/"})
    public List<DataPointResponse> list(@RequestParam(required = false) String category,
            @RequestParam(name = "is_active", defaultValue = "true") boolean isActive) {
        return service.listDataPoints(category, isActive);
    }

    @GetMapping("/{code}")
    public DataPointResponse get(@PathVariable String code) {
        return service.getDataPoint(code)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, NOT_FOUND));
    }

    @PostMapping("/api-references")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiReferenceResponse createApiReference(@Valid @RequestBody ApiReferenceCreateRequest request) {
        if (service.getDataPoint(request.dataPointCode()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, NOT_FOUND);
        }
        return service.createApiReference(request);
    }

    @GetMapping("/{code}/api-references")
    public List<ApiReferenceResponse> listApiReferences(@PathVariable String code,
            @RequestParam(name = "is_active", defaultValue = "true") boolean isActive) {
        return service.getApiReferences(code, isActive);
    }

    @PostMapping("/html-references")
    @ResponseStatus(HttpStatus.CREATED)
    public HtmlReferenceResponse createHtmlReference(@Valid @RequestBody HtmlReferenceCreateRequest request) {
        if (service.getDataPoint(request.dataPointCode()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, NOT_FOUND);
        }
        return service.createHtmlReference(request);
    }

    @GetMapping("/{code}/html-references")
    public List<HtmlReferenceResponse> listHtmlReferences(@PathVariable String code,
            @RequestParam(name = "is_active", defaultValue = "true") boolean isActive) {
        return service.getHtmlReferences(code, isActive);
    }

    /** Body: JSON array string, mis. {@code ["transaction_amount", "user_profile"]}. */
    @PostMapping("/context")
    public LlmContext context(@RequestBody List<String> mentionedCodes) {
        return service.getContextForMentions(mentionedCodes);
    }
}
