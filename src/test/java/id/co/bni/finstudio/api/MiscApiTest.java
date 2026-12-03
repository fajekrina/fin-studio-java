package id.co.bni.finstudio.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import id.co.bni.finstudio.common.web.ApiKeyAuthenticator;
import id.co.bni.finstudio.user.application.UserDtos.UserRegisterRequest;
import id.co.bni.finstudio.user.application.UserDtos.UserUpdateRequest;
import id.co.bni.finstudio.user.application.UserService;
import id.co.bni.finstudio.common.id.UlidGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** /api/generate, error di luar controller, dan operasi service yang tidak diekspos. */
class MiscApiTest extends ApiTestSupport {

    @Autowired UserService userService;
    @Autowired ApiKeyAuthenticator apiKeys;

    @Test
    void generateWorksAgain() throws Exception {
        LLM.stubFor(post(urlEqualTo("/chat/completions")).willReturn(aResponse().withBody(
                "{\"choices\":[{\"message\":{\"content\":\"{\\\"content\\\":\\\"hai\\\"}\"}}]}")));
        mvc.perform(MockMvcRequestBuilders.post("/api/generate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prompt\":\"halo\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("hai"))
                .andExpect(jsonPath("$.html").value((Object) null));
    }

    @Test
    void generateFailureIs500WithDetail() throws Exception {
        LLM.stubFor(post(urlEqualTo("/chat/completions")).willReturn(aResponse().withStatus(401).withBody("no")));
        mvc.perform(MockMvcRequestBuilders.post("/api/generate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prompt\":\"halo\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("Failed to generate response: Error code: 401 - no"));
    }

    @Test
    void errorControllerHasFastApiShape() throws Exception {
        mvc.perform(get("/error").requestAttr("jakarta.servlet.error.status_code", 404))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Not Found"));
        mvc.perform(get("/error").requestAttr("jakarta.servlet.error.status_code", 500))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("Internal server error"));
    }

    @Test
    void unsupportedMediaType() throws Exception {
        mvc.perform(MockMvcRequestBuilders.post("/api/generate").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void userServiceUpdateAndLookup() {
        String email = UlidGenerator.newId().toLowerCase() + "@example.com";
        var profile = userService.register(new UserRegisterRequest(email, "Awal", "p1"));
        assertThat(userService.getByEmail(email)).isPresent();
        var updated = userService.updateUser(profile.userId(), new UserUpdateRequest("Baru", "p2")).orElseThrow();
        assertThat(updated.name()).isEqualTo("Baru");
        assertThat(userService.updateUser("missing", new UserUpdateRequest(null, null))).isEmpty();
    }

    @Test
    void apiKeysUnconfiguredMeansDevelopmentMode() {
        assertThat(apiKeys.isConfigured()).isFalse();
        assertThat(apiKeys.validate("anything")).contains("development-mode");
        assertThat(apiKeys.validate(null)).isEmpty();
    }
}
