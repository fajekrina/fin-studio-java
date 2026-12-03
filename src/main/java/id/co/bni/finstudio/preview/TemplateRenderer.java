package id.co.bni.finstudio.preview;

import com.hubspot.jinjava.Jinjava;
import com.hubspot.jinjava.JinjavaConfig;
import com.hubspot.jinjava.interpret.Context;
import com.hubspot.jinjava.loader.ResourceNotFoundException;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Render {@code html_content} sebagai template Jinja memakai Jinjava, dengan konfigurasi ketat:
 * resolver read-only, tanpa nested interpretation, batas kedalaman/ukuran, tag include/import/from/extends
 * dimatikan dan resource locator menolak semua file. Konteks hanya berisi Map/nilai primitif.
 */
@Component
public class TemplateRenderer {

    private final Jinjava jinjava;

    public TemplateRenderer() {
        JinjavaConfig config = JinjavaConfig.newBuilder()
                .withReadOnlyResolver(true)
                .withNestedInterpretationEnabled(false)
                .withFailOnUnknownTokens(false)
                .withMaxRenderDepth(10)
                .withEnableRecursiveMacroCalls(false)
                .withMaxMacroRecursionDepth(10)
                .withMaxOutputSize(5_000_000)
                .withMaxStringLength(5_000_000)
                .withMaxListSize(10_000)
                .withMaxMapSize(10_000)
                .withRangeLimit(10_000)
                .withRestrictedMethods(Set.of("getClass", "getClassLoader", "forName", "newInstance", "invoke",
                        "getRuntime", "exec", "getDeclaredMethod", "getMethod", "getDeclaredField", "getField"))
                .withRestrictedProperties(Set.of("class", "classLoader", "declaringClass", "module"))
                .withDisabled(Map.of(Context.Library.TAG, Set.of("include", "import", "from", "extends")))
                .build();
        this.jinjava = new Jinjava(config);
        this.jinjava.setResourceLocator((name, encoding, interpreter) -> {
            throw new ResourceNotFoundException("Template loading is disabled: " + name);
        });
    }

    public String render(String template, Map<String, Object> context) {
        return jinjava.render(template, context);
    }
}
