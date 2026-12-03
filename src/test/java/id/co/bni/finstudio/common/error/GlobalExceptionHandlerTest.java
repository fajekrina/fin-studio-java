package id.co.bni.finstudio.common.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Format error FastAPI. */
@WebMvcTest(controllers = GlobalExceptionHandlerTest.ErrorTestController.class)
@Import(GlobalExceptionHandlerTest.ErrorTestController.class)
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void httpExceptionStyleDetail() throws Exception {
        mvc.perform(get("/test/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Widget not found"));
    }

    @Test
    void applicationExceptionUsesErrorObject() throws Exception {
        mvc.perform(get("/test/application"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.message").value("Something went wrong"))
                .andExpect(jsonPath("$.error.code").value("widget_failed"));
    }

    @Test
    void unexpectedExceptionIsGeneric() throws Exception {
        mvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("Internal server error"));
    }

    @Test
    void bodyValidationIs422WithLoc() throws Exception {
        mvc.perform(post("/test/body").contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"\"}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail[0].loc[0]").value("body"))
                .andExpect(jsonPath("$.detail[0].loc[1]").value("content"))
                .andExpect(jsonPath("$.detail[0].type").value("missing"));
    }

    @Test
    void invalidJsonIs422() throws Exception {
        mvc.perform(post("/test/body").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail[0].type").value("json_invalid"));
    }

    @Test
    void missingQueryParamIs422() throws Exception {
        mvc.perform(get("/test/query"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail[0].loc[0]").value("query"))
                .andExpect(jsonPath("$.detail[0].loc[1]").value("page"))
                .andExpect(jsonPath("$.detail[0].type").value("missing"));
    }

    @Test
    void wrongQueryParamTypeIs422() throws Exception {
        mvc.perform(get("/test/query").param("page", "abc"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail[0].loc[1]").value("page"));
    }

    @Test
    void methodNotAllowedIs405() throws Exception {
        mvc.perform(delete("/test/not-found"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.detail").value("Method Not Allowed"));
    }

    @Test
    void unknownRouteIs404() throws Exception {
        mvc.perform(get("/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Not Found"))
                .andExpect(jsonPath("$.timestamp").doesNotExist());
    }

    @Test
    void camelCaseFieldBecomesSnakeCase() {
        assertThat(GlobalExceptionHandler.toSnakeCase("pageSize")).isEqualTo("page_size");
        assertThat(GlobalExceptionHandler.toSnakeCase("content")).isEqualTo("content");
    }

    @RestController
    static class ErrorTestController {

        @GetMapping("/test/not-found")
        String notFound() {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Widget not found");
        }

        @GetMapping("/test/application")
        String application() {
            throw new ApplicationException("widget_failed", "db timeout on widgets", "Something went wrong");
        }

        @GetMapping("/test/boom")
        String boom() {
            throw new IllegalStateException("boom");
        }

        @PostMapping("/test/body")
        String body(@Valid @RequestBody ContentRequest request) {
            return request.content();
        }

        @GetMapping("/test/query")
        int query(@RequestParam int page) {
            return page;
        }

        @GetMapping("/test/min")
        int min(@RequestParam @jakarta.validation.constraints.Min(1) int pageSize) {
            return pageSize;
        }

        @GetMapping("/test/path/{id}")
        int path(@org.springframework.web.bind.annotation.PathVariable int id) {
            return id;
        }

        @PostMapping("/test/size")
        String size(@Valid @RequestBody SizeRequest request) {
            return request.pageSize();
        }
    }

    record ContentRequest(@NotBlank String content) {}

    record SizeRequest(@jakarta.validation.constraints.Size(max = 2) String pageSize) {}

    @Test
    void parameterConstraintIs422() throws Exception {
        mvc.perform(get("/test/min").param("pageSize", "0"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail[0].loc[0]").value("query"))
                .andExpect(jsonPath("$.detail[0].loc[1]").value("pageSize"))
                .andExpect(jsonPath("$.detail[0].type").value("value_error"));
    }

    @Test
    void pathTypeMismatchIs422() throws Exception {
        mvc.perform(get("/test/path/abc"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail[0].loc[0]").value("path"))
                .andExpect(jsonPath("$.detail[0].msg").value("Input should be a valid int"));
    }

    @Test
    void bodyConstraintUsesSnakeCaseLocAndValueError() throws Exception {
        mvc.perform(post("/test/size").contentType(MediaType.APPLICATION_JSON).content("{\"page_size\":\"abcd\"}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail[0].loc[1]").value("page_size"))
                .andExpect(jsonPath("$.detail[0].type").value("value_error"));
    }
}
