package fr.isep.simrecrut.service.assessment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Shared storage/receipt JSON handling for case workflows. */
final class CaseJson {
    private final ObjectMapper json;

    CaseJson(ObjectMapper json) { this.json = json; }

    JsonNode read(String value) {
        try { return value == null ? json.nullNode() : json.readTree(value); }
        catch (Exception error) { throw CaseException.dependency(); }
    }

    String write(Object value) {
        try { return json.writeValueAsString(value); }
        catch (Exception error) { throw CaseException.dependency(); }
    }
}
