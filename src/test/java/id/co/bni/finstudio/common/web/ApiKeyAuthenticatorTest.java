package id.co.bni.finstudio.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Parsing API key multi-label , setara _parse_api_keys / _validate_api_key. */
class ApiKeyAuthenticatorTest {

    @Test
    void parsesSingleAndLabelledKeys() {
        assertThat(ApiKeyAuthenticator.parse("secret")).containsExactly(java.util.Map.entry("secret", "default"));
        assertThat(ApiKeyAuthenticator.parse("only:admin")).containsEntry("only", "admin");
        assertThat(ApiKeyAuthenticator.parse("k1:admin, k2:readonly ,k3"))
                .containsEntry("k1", "admin").containsEntry("k2", "readonly").containsEntry("k3", "default");
        assertThat(ApiKeyAuthenticator.parse("k:a:b")).containsEntry("k", "a:b");
        assertThat(ApiKeyAuthenticator.parse(null)).isEmpty();
    }

    @Test
    void extractsKeyFromHeaders() {
        assertThat(ApiKeyAuthenticator.extractKey("abc", "Bearer zzz")).isEqualTo("abc");
        assertThat(ApiKeyAuthenticator.extractKey(null, "bearer zzz")).isEqualTo("zzz");
        assertThat(ApiKeyAuthenticator.extractKey(null, "Basic x")).isNull();
    }
}
