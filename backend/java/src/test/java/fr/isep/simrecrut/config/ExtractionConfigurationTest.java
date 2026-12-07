package fr.isep.simrecrut.config;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.isep.simrecrut.service.job.JobException;
import fr.isep.simrecrut.service.job.JobRequirementExtractor;
import jakarta.validation.Validator;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.ClassPathResource;

class ExtractionConfigurationTest {
    private PropertySourcesPropertyResolver configuration(Map<String, Object> supplied) throws Exception {
        var sources = new MutablePropertySources();
        sources.addFirst(new MapPropertySource("supplied", supplied));
        for (var source : new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml")))
            sources.addLast(source);
        return new PropertySourcesPropertyResolver(sources);
    }

    @Test void missingProviderSettingsResolveButExtractionRemainsUnavailable() throws Exception {
        var properties = configuration(Map.of());
        String base = properties.getRequiredProperty("simrecrut.extraction.deepseek.base-url");
        String key = properties.getRequiredProperty("simrecrut.extraction.deepseek.api-key");
        assertEquals("https://api.deepseek.com", base);
        assertEquals("", key);
        assertEquals("", properties.getRequiredProperty("simrecrut.extraction.cv.api-key"));
        var extractor = new JobRequirementExtractor(new ObjectMapper(), mock(Validator.class), base, key, "test-model");
        try { assertEquals(503, assertThrows(JobException.class, extractor::requireConfigured).status()); }
        finally { extractor.shutdown(); }
    }

    @Test void suppliedProviderSettingsAndCvOverrideKeepTheirPriority() throws Exception {
        var properties = configuration(Map.of("DEEPSEEK_BASE_URL", "https://extractor.example.invalid",
                "DEEPSEEK_API_KEY", "synthetic-provider-key", "CV_DEEPSEEK_API_KEY", "synthetic-cv-key"));
        assertEquals("https://extractor.example.invalid", properties.getRequiredProperty("simrecrut.extraction.deepseek.base-url"));
        assertEquals("https://extractor.example.invalid", properties.getRequiredProperty("simrecrut.extraction.cv.base-url"));
        assertEquals("synthetic-provider-key", properties.getRequiredProperty("simrecrut.extraction.deepseek.api-key"));
        assertEquals("synthetic-cv-key", properties.getRequiredProperty("simrecrut.extraction.cv.api-key"));
    }
}
