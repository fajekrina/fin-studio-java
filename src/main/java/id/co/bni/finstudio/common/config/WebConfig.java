package id.co.bni.finstudio.common.config;

import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * CORS setara CORSMiddleware di {@code http_app/__init__.py}: hanya aktif jika CORS_ORIGINS diisi,
 * dengan allow_credentials=true.
 */
@Configuration
@EnableConfigurationProperties(FinStudioProperties.class)
public class WebConfig implements WebMvcConfigurer {

    private final FinStudioProperties properties;

    public WebConfig(FinStudioProperties properties) {
        this.properties = properties;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        List<String> origins = ListValueParser.parse(properties.cors().origins());
        if (origins.isEmpty()) {
            return;
        }
        registry.addMapping("/**")
                // allowedOriginPatterns agar "*" tetap valid bersama allowCredentials(true).
                .allowedOriginPatterns(origins.toArray(String[]::new))
                .allowedMethods(ListValueParser.parse(properties.cors().methods()).toArray(String[]::new))
                .allowedHeaders(ListValueParser.parse(properties.cors().headers()).toArray(String[]::new))
                .allowCredentials(true);
    }
}
