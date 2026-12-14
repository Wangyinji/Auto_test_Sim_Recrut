package fr.isep.simrecrut.integration.pdf;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.*;
import fr.isep.simrecrut.service.assessment.CaseException;
import fr.isep.simrecrut.workspace.Facts;
import java.io.IOException;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/** Suggest reviewable CV facts with local rules and OCR only; nothing leaves this machine. */
@Component
public class LocalCvFactExtractor {
    public static final String VERSION = "local-rules-v3";
    public static final String NO_SOURCE = "CV_EXTRACTION_NO_SOURCE";
    public static final String UNAVAILABLE = "CV_EXTRACTION_UNAVAILABLE";
    public static final String INVALID_DRAFT = "CV_EXTRACTION_INVALID_DRAFT";
    private static final Map<String, List<String>> CODE_FIELDS = Map.of(
            "skills", List.of("skillCode", "skillCodes"),
            "experience", List.of("roleFamilyCode", "roleFamilyCodes"),
            "education", List.of("degreeLevelCode", "degreeLevelCodes", "subjectCode", "subjectCodes"),
            "languages", List.of("languageCode", "languageCodes", "levelCode", "languageLevelCodes"),
            "projects", List.of());
    private final ObjectMapper json;
    private final CvPdfReader reader;

    public LocalCvFactExtractor(ObjectMapper json, CvPdfReader reader) {
        this.json = json;
        this.reader = reader;
    }

    /** Return a draft whose codes all belong to the matching rule's catalogues. */
    public ObjectNode extract(byte[] pdf, Supplier<JsonNode> catalogues) {
        List<CvPdfReader.PdfPage> pages;
        try { pages = reader.readPdf(pdf); }
        catch (IllegalArgumentException error) { throw new CaseException(422, NO_SOURCE, "The CV contains no readable text."); }
        catch (IOException error) { throw new CaseException(503, UNAVAILABLE, "CV extraction is temporarily unavailable."); }
        JsonNode catalogue = catalogues.get();
        ObjectNode draft = json.createObjectNode();
        ObjectNode professional = draft.putObject("professional");
        for (String group : List.of("skills", "experience", "education", "languages", "projects")) professional.putArray(group);
        Set<String> warnings = new LinkedHashSet<>();
        ProfessionalFactExtractor rules = new ProfessionalFactExtractor();
        for (CvPdfReader.PdfPage page : pages) {
            if (page.ocr()) warnings.add("Local OCR was used on a page. Verify the extracted evidence.");
            rules.extract(professional, page.text(), page.number());
        }
        CODE_FIELDS.forEach((group, fields) -> useCatalogueCodes(professional.withArray(group), fields, catalogue, warnings));
        professional.setAll(new CvProfileExtractor().extract(pages, pdf));
        ArrayNode list = draft.putArray("warnings");
        warnings.forEach(list::add);
        try { draft = Facts.validate(draft); }
        catch (IllegalArgumentException error) {
            throw new CaseException(422, INVALID_DRAFT, "The extracted facts could not be verified.");
        }
        return draft.put("extractionVersion", VERSION);
    }

    private static void useCatalogueCodes(ArrayNode facts, List<String> fields, JsonNode catalogue, Set<String> warnings) {
        for (Iterator<JsonNode> items = facts.iterator(); items.hasNext();) {
            ObjectNode fact = (ObjectNode) items.next();
            boolean supported = true;
            for (int i = 0; i < fields.size(); i += 2) {
                String code = match(catalogue.path(fields.get(i + 1)), fact.path(fields.get(i)).asText());
                if (code == null) supported = false; else fact.put(fields.get(i), code);
            }
            if (!supported) {
                items.remove();
                warnings.add("Some details could not be matched to a known code. Add them manually if they are relevant.");
                continue;
            }
            codes(fact, "supportedSkillCodes", catalogue.path("skillCodes"));
            codes(fact, "supportedConditionCodes", catalogue.path("conditionCodes"));
        }
    }
    private static void codes(ObjectNode fact, String field, JsonNode allowed) {
        if (!fact.has(field)) return;
        Set<String> values = new LinkedHashSet<>();
        for (JsonNode value : fact.path(field)) {
            String code = match(allowed, value.asText());
            if (code != null) values.add(code);
        }
        ArrayNode target = fact.putArray(field);
        values.forEach(target::add);
    }
    /** Display names and codes differ only in case and separators: "Spring Boot" is SPRING_BOOT. */
    private static String match(JsonNode allowed, String value) {
        String wanted = key(value);
        for (JsonNode code : allowed) if (key(code.asText()).equals(wanted)) return code.asText();
        return null;
    }
    private static String key(String value) { return value.replaceAll("[ _-]", "").toUpperCase(Locale.ROOT); }
}
