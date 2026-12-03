package id.co.bni.finstudio.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.co.bni.finstudio.common.id.UlidGenerator;
import id.co.bni.finstudio.user.application.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/** Kontrak users & data points. */
class UserAndDataPointApiTest extends ApiTestSupport {

    @Autowired UserService userService;

    @Test
    void registerReturns201WithoutPassword() throws Exception {
        String email = UlidGenerator.newId().toLowerCase() + "@Example.COM";
        mvc.perform(post("/api/users/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"name\":\"Budi\",\"password\":\"SecurePass123!\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user_id").isString())
                .andExpect(jsonPath("$.email").value(email.replace("@Example.COM", "@example.com")))
                .andExpect(jsonPath("$.is_active").value(true))
                .andExpect(jsonPath("$.created_at").isString())
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void duplicateEmailIs400() throws Exception {
        String body = "{\"email\":\"dup-" + UlidGenerator.newId().toLowerCase()
                + "@example.com\",\"name\":\"A\",\"password\":\"x\"}";
        mvc.perform(post("/api/users/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/users/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Email already registered"));
    }

    @Test
    void invalidRegistrationIs422() throws Exception {
        mvc.perform(post("/api/users/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"name\":\"A\"}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail").isArray());
    }

    /** Field teks wajib berisi "" ditolak 422 (Oracle menyimpan "" sebagai NULL di kolom NOT NULL). */
    @Test
    void emptyRequiredStringsAre422() throws Exception {
        mvc.perform(post("/api/users/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"kosong@test.invalid\",\"name\":\"\",\"password\":\"x\"}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail[0].loc[1]").value("name"))
                .andExpect(jsonPath("$.detail[0].type").value("string_too_short"));
        mvc.perform(post("/api/data-points/").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"\",\"name\":\"x\"}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail[0].loc[1]").value("code"));
        mvc.perform(post("/api/data-points/api-references").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"data_point_code\":\"transaction_amount\",\"name\":\"x\",\"uri\":\"/x\","
                                + "\"response_example\":\"\"}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail[0].loc[1]").value("response_example"))
                .andExpect(jsonPath("$.detail[0].msg").value("String should have at least 1 character"));
        mvc.perform(post("/api/data-points/html-references").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"data_point_code\":\"transaction_amount\",\"name\":\"x\",\"html_content\":\"\"}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail[0].loc[1]").value("html_content"));
    }

    @Test
    void unknownUserIs404() throws Exception {
        mvc.perform(get("/api/users/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("User not found"));
    }

    /** Hash buatan Python bcrypt ($2b$) harus bisa diverifikasi. Vektor uji OpenBSD. */
    @Test
    void verifiesPythonStyleBcryptHash() {
        assertThat(userService.verifyPassword("U*U", "$2b$05$CCCCCCCCCCCCCCCCCCCCC.E5YPO9kmyuRGyh0XouQYb4YMJKvyOeW"))
                .isTrue();
    }

    @Test
    void dataPointLifecycleAndContext() throws Exception {
        String a = "dp_a_" + UlidGenerator.newId().toLowerCase();
        String b = "dp_b_" + UlidGenerator.newId().toLowerCase();
        // dengan dan tanpa trailing slash
        mvc.perform(post("/api/data-points/").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + a + "\",\"name\":\"A\",\"category\":\"financial\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data_point_code").value(a))
                .andExpect(jsonPath("$.description").value((Object) null));
        mvc.perform(post("/api/data-points").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + b + "\",\"name\":\"B\"}"))
                .andExpect(status().isCreated());

        // duplikat: 500 generik (perilaku Python)
        mvc.perform(post("/api/data-points/").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + a + "\",\"name\":\"A\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("Internal server error"));

        mvc.perform(post("/api/data-points/api-references").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"data_point_code\":\"" + a + "\",\"name\":\"Get A\",\"uri\":\"/api/a\","
                                + "\"response_example\":\"{}\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.http_method").value("GET"))
                .andExpect(jsonPath("$.request_example").value((Object) null));
        mvc.perform(post("/api/data-points/html-references").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"data_point_code\":\"" + a + "\",\"name\":\"Card\",\"html_content\":\"<div/>\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/data-points/api-references").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"data_point_code\":\"missing\",\"name\":\"x\",\"uri\":\"/x\","
                                + "\"response_example\":\"{}\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Data point not found"));

        mvc.perform(get("/api/data-points/" + a + "/api-references"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].name").value("Get A"));
        mvc.perform(get("/api/data-points/").param("category", "financial"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/data-points/nope"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Data point not found"));

        // urutan mengikuti input, kode tidak dikenal dilewati
        mvc.perform(post("/api/data-points/context").contentType(MediaType.APPLICATION_JSON)
                        .content("[\"" + b + "\", \"unknown_code\", \"" + a + "\"]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data_points[0].code").value(b))
                .andExpect(jsonPath("$.data_points[1].code").value(a))
                .andExpect(jsonPath("$.data_points.length()").value(2))
                .andExpect(jsonPath("$.api_references[0].data_point").value(a))
                .andExpect(jsonPath("$.api_references[0].method").value("GET"))
                .andExpect(jsonPath("$.html_references[0].html").value("<div/>"));
    }
}
