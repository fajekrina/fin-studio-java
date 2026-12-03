package id.co.bni.finstudio.llm.web;

import id.co.bni.finstudio.llm.application.GenerateResponse;
import id.co.bni.finstudio.llm.application.LlmService;
import id.co.bni.finstudio.llm.port.LlmCallContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * {@code POST /api/generate}. Di Python rusak (LLMService() tanpa argumen, selalu 500): diperbaiki.
 */
@RestController
public class GenerateController {

    private final LlmService llmService;

    public GenerateController(LlmService llmService) {
        this.llmService = llmService;
    }

    @PostMapping({"/api/generate", "/api/generate/"})
    public GenerateResponse generate(@Valid @RequestBody GenerateRequest request) {
        try {
            return llmService.generate(request.prompt(), LlmCallContext.empty());
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Failed to generate response: " + e.getMessage(), e);
        }
    }

    public record GenerateRequest(@NotNull String prompt) {}
}
