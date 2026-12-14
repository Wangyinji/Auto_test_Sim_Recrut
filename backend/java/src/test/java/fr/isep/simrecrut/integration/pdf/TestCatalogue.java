package fr.isep.simrecrut.integration.pdf;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

/** The catalogues of the matching rule that the application really uses. */
public final class TestCatalogue {
    private TestCatalogue() { }
    public static JsonNode load() {
        try {
            return new ObjectMapper().readTree(Path.of("../../model_artifacts/rules/objective-curated-v8-online-v1.json").toFile())
                    .path("catalogs");
        } catch (IOException error) { throw new UncheckedIOException(error); }
    }
}
