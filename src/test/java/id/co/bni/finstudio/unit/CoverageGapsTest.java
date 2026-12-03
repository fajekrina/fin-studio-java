package id.co.bni.finstudio.unit;

import static org.assertj.core.api.Assertions.assertThat;

import id.co.bni.finstudio.common.error.ApplicationException;
import id.co.bni.finstudio.common.error.ErrorBodies;
import id.co.bni.finstudio.common.error.TypedException;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Bentuk body error & helper kecil yang belum tercakup test API. */
class CoverageGapsTest {

    @Test
    void errorBodies() {
        assertThat(ErrorBodies.detail("x")).isEqualTo(Map.of("detail", "x"));
        assertThat(ErrorBodies.internal()).isEqualTo(Map.of("error", "Internal server error"));
        assertThat(ErrorBodies.application("pub", "code")).isEqualTo(
                Map.of("error", Map.of("message", "pub", "code", "code")));
    }

    @Test
    void applicationExceptionKeepsMessages() {
        ApplicationException e = new ApplicationException("c", "internal", "public", Map.of("k", 1));
        assertThat(e.getInternalMessage()).isEqualTo("internal");
        assertThat(e.getPublicMessage()).isEqualTo("public");
        assertThat(e.getMetadata()).containsEntry("k", 1);
    }

    @Test
    void typedExceptionType() {
        assertThat(TypedException.typeOf(new TypedException("ValueError", "x"))).isEqualTo("ValueError");
        assertThat(TypedException.typeOf(new IllegalStateException())).isEqualTo("IllegalStateException");
    }
}
