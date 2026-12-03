package id.co.bni.finstudio.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import id.co.bni.finstudio.carding.domain.CardingVersionRepository;
import id.co.bni.finstudio.common.id.UlidGenerator;
import id.co.bni.finstudio.widget.domain.Widget;
import id.co.bni.finstudio.widget.domain.WidgetRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

/** Widgets, versions, carding, preview, SQL preview. */
@TestPropertySource(properties = "fin-studio.sql-preview.enabled=true")
class WidgetApiTest extends ApiTestSupport {

    @Autowired WidgetRepository widgets;
    @Autowired CardingVersionRepository cards;

    private String newWidget(String status) {
        return widgets.saveAndFlush(new Widget(UlidGenerator.newId(), MOCK_USER, "W " + status, "desc", status, null))
                .getWidgetId();
    }

    /** "" di field teks wajib ditolak 422; field opsional (description) "" tersimpan sebagai null di Oracle. */
    @Test
    void emptyStringsOnWidgetsAndVersions() throws Exception {
        String id = newWidget("draft");
        mvc.perform(post("/api/widgets/" + id + "/versions").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"html_content\":\"\"}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail[0].loc[1]").value("html_content"))
                .andExpect(jsonPath("$.detail[0].type").value("string_too_short"));
        mvc.perform(patch("/api/widgets/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail[0].loc[1]").value("name"));

        mvc.perform(patch("/api/widgets/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/widgets/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value((Object) null));
    }

    @Test
    void paginationValidationMessages() throws Exception {
        mvc.perform(get("/api/widgets/").param("page", "0"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("Page must be >= 1"));
        mvc.perform(get("/api/widgets/").param("page_size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Page size must be between 1 and 100"));
        mvc.perform(get("/api/widgets/").param("page", "abc")).andExpect(status().is(422));
    }

    @Test
    void listingExcludesDeletedWithPaginationShape() throws Exception {
        String filter = "st_" + UlidGenerator.newId().toLowerCase();
        widgets.saveAndFlush(new Widget(UlidGenerator.newId(), MOCK_USER, "A", null, filter, null));
        widgets.saveAndFlush(new Widget(UlidGenerator.newId(), MOCK_USER, "B", null, filter, null));
        widgets.saveAndFlush(new Widget(UlidGenerator.newId(), MOCK_USER, "C", null, filter, null));
        mvc.perform(get("/api/widgets").param("status_filter", filter).param("page_size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.page_size").value(2))
                .andExpect(jsonPath("$.total_pages").value(2))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].current_version_id").value((Object) null));
    }

    @Test
    void patchDeleteArchive() throws Exception {
        String id = newWidget("draft");
        mvc.perform(patch("/api/widgets/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"New\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New"))
                .andExpect(jsonPath("$.description").value("desc"));
        mvc.perform(post("/api/widgets/" + id + "/archive"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("archived"));
        mvc.perform(delete("/api/widgets/" + id))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("deleted"));
        mvc.perform(get("/api/widgets/" + id))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Widget not found"));
        mvc.perform(delete("/api/widgets/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void versionsWithCardCreateAndUpdate() throws Exception {
        String id = newWidget("draft");
        String v1 = JsonPath.read(mvc.perform(post("/api/widgets/" + id + "/versions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"html_content\":\"<p>{{ nama }}</p>\",\"card_content\":{\"header\":\"H1\"},"
                                + "\"rules_sql\":\"SELECT 1\",\"data_point_codes\":[\"transaction_amount\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version_number").value(1))
                .andExpect(jsonPath("$.card_content.header").value("H1"))
                .andExpect(jsonPath("$.chat_message_id").value((Object) null))
                .andReturn().getResponse().getContentAsString(), "$.version_id");

        mvc.perform(post("/api/widgets/" + id + "/versions").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"html_content\":\"<p>v2</p>\",\"card_content\":{\"header\":\"H2\"}}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.version_number").value(2));
        assertThat(cards.findByWidgetIdAndActiveTrue(id)).hasSize(1);

        // update mode: version_number terisi
        mvc.perform(post("/api/widgets/" + id + "/versions").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"html_content\":\"<p>v1b</p>\",\"version_number\":1,\"card_content\":{\"x\":1}}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version_id").value(v1))
                .andExpect(jsonPath("$.html_content").value("<p>v1b</p>"));
        // update versi yang tidak ada: 500 generik, sama seperti Python
        mvc.perform(post("/api/widgets/" + id + "/versions").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"html_content\":\"x\",\"version_number\":99}"))
                .andExpect(status().isInternalServerError());

        // semua versi memakai kartu aktif terbaru, sama seperti Python
        mvc.perform(get("/api/widgets/" + id + "/versions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].version_number").value(2))
                .andExpect(jsonPath("$[1].card_content.header").value("H2"));
        mvc.perform(get("/api/widgets/" + id)).andExpect(jsonPath("$.current_version_id").isString());
        mvc.perform(get("/api/widgets/" + id + "/versions/" + v1 + "/data-points"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0]").value("transaction_amount"));
        mvc.perform(get("/api/widgets/" + newWidget("draft") + "/versions/" + v1))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Version not found"));
        mvc.perform(post("/api/widgets/nope/versions").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"html_content\":\"x\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Widget not found"));
    }

    @Test
    void previewRendersTemplateWithQueryOverride() throws Exception {
        String id = newWidget("draft");
        mvc.perform(post("/api/widgets/" + id + "/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"html_content\":\"<h1>{{ widget_title }}</h1><p>{{ nama }}|{{ age + 1 }}"
                        + "{% if has_lifegoals %}|LG{% endif %}</p>\"}"))
                .andExpect(status().isCreated());
        for (String path : new String[] {"/widgets/", "/api/widgets/"}) {
            mvc.perform(get(path + id + "/preview").param("nama", "John").param("age", "30")
                            .param("has_lifegoals", "true"))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                    .andExpect(content().string("<h1>W draft</h1><p>John|31|LG</p>"));
        }
    }

    @Test
    void previewErrorsAndSandbox() throws Exception {
        mvc.perform(get("/widgets/nope/preview"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Widget not found"));
        String noVersion = newWidget("draft");
        mvc.perform(get("/widgets/" + noVersion + "/preview"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Widget Version not found"));

        String id = newWidget("draft");
        mvc.perform(post("/api/widgets/" + id + "/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"html_content\":\"[{{ nama.getClass() }}][{% include 'application.yml' %}]\"}"));
        String html = mvc.perform(get("/widgets/" + id + "/preview").param("nama", "x"))
                .andReturn().getResponse().getContentAsString();
        assertThat(html).doesNotContain("java.lang").doesNotContain("spring:");
    }

    @Test
    void sqlPreviewRulesAndSafety() throws Exception {
        String id = newWidget("draft");
        mvc.perform(post("/api/widgets/" + id + "/sql/preview").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value("Widget version not found"));

        mvc.perform(post("/api/widgets/" + id + "/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"html_content\":\"<p/>\",\"card_content\":{\"a\":1},\"rules_sql\":\"SELECT 42 AS answer\"}"));
        mvc.perform(post("/widgets/" + id + "/sql/preview").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.rows[0].answer").value(42));

        // Oracle: titik koma di akhir dibuang (driver menolaknya); label ANSWER tanpa kutip -> "answer",
        // alias berkutip huruf campuran dibiarkan.
        mvc.perform(post("/api/widgets/" + id + "/sql/preview").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sql\":\"SELECT 7 AS seven, 8 AS \\\"Eight\\\" ;\"}"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.rows[0].seven").value(7))
                .andExpect(jsonPath("$.rows[0].Eight").value(8));

        mvc.perform(post("/api/widgets/" + id + "/sql/preview").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sql\":\"DELETE FROM users\"}"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value("Only SELECT queries are allowed"));
        mvc.perform(post("/api/widgets/" + id + "/sql/preview").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sql\":\"SELECT 1; DELETE FROM users\"}"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value("Only a single SELECT statement is allowed"));
        mvc.perform(post("/api/widgets/" + id + "/sql/preview").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sql\":\"SELECT * FROM tabel_tidak_ada\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.rows.length()").value(0))
                .andExpect(jsonPath("$.error").isString());
    }
}
