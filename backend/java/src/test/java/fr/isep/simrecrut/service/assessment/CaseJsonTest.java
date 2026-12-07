package fr.isep.simrecrut.service.assessment;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CaseJsonTest {
    private final CaseJson codec = new CaseJson(new ObjectMapper());

    @Test void nullAndUnicodeRoundTripRetainStorageSemantics() {
        assertTrue(codec.read(null).isNull());
        assertTrue(codec.read(codec.write(null)).isNull());
        var value = Map.of("text", "\u4e2d\u6587 résumé", "score", 0);
        assertEquals(new ObjectMapper().valueToTree(value), codec.read(codec.write(value)));
    }

    @Test void malformedStorageAndUnserializableReceiptsUseSafeDependencyError() {
        CaseException malformed = assertThrows(CaseException.class, () -> codec.read("{private broken JSON"));
        assertEquals(503, malformed.status());
        assertFalse(malformed.getMessage().contains("private"));
        CaseException unsupported = assertThrows(CaseException.class, () -> codec.write(new Object()));
        assertEquals(malformed.code(), unsupported.code());
    }
}
