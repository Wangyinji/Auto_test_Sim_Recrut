package fr.isep.simrecrut.integration.pdf;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.isep.simrecrut.service.assessment.CaseException;
import java.io.ByteArrayOutputStream;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import org.junit.jupiter.api.Test;

class LocalCvFactExtractorTest {
    private final LocalCvFactExtractor extractor = new LocalCvFactExtractor(new ObjectMapper(), new CvPdfReader());

    @Test void returnsEveryGroupWithCodesFromTheMatchingRule() throws Exception {
        JsonNode draft = extractor.extract(pdf("Skills", "Java, Spring Boot, Java", "Experience",
                "Software Engineer 2020-01 - 2022-06", "Built services with Java and Docker", "Education",
                "Master Computer Science", "Languages", "English C1", "Projects", "Web API with Spring Boot"), TestCatalogue::load);
        JsonNode facts = draft.path("professional");
        assertEquals("[\"JAVA\",\"SPRING_BOOT\",\"DOCKER\"]", facts.path("skills").findValuesAsText("skillCode").stream()
                .map(code -> '"' + code + '"').toList().toString().replace(" ", ""));
        assertEquals("[\"JAVA\",\"DOCKER\"]", facts.at("/experience/0/supportedSkillCodes").toString());
        assertEquals("MASTER", facts.at("/education/0/degreeLevelCode").asText());
        assertEquals("C1", facts.at("/languages/0/levelCode").asText());
        assertEquals("[\"API_DEVELOPMENT\",\"WEB_APPLICATION\"]", facts.at("/projects/0/supportedConditionCodes").toString());
        assertEquals(1, facts.at("/skills/0/evidence/page").asInt());
        assertEquals(LocalCvFactExtractor.VERSION, draft.path("extractionVersion").asText());
        assertTrue(draft.path("warnings").isEmpty());
    }

    @Test void contactDetailsStayInThePersonalGroup() throws Exception {
        JsonNode facts = extractor.extract(pdf("Test Person", "test@example.com", "Skills", "Java and Docker"),
                TestCatalogue::load).path("professional");
        assertTrue(facts.path("personal").toString().contains("test@example.com"));
        for (String group : new String[]{"skills", "experience", "education", "languages", "projects"}) {
            assertFalse(facts.path(group).toString().contains("example.com"), group);
        }
    }

    @Test void valuesOutsideTheRuleAreLeftOutWithAWarning() throws Exception {
        JsonNode draft = extractor.extract(pdf("Skills", "Java and Docker", "Languages", "French fluent"), TestCatalogue::load);
        assertTrue(draft.at("/professional/languages").isEmpty());
        assertEquals("Some details could not be matched to a known code. Add them manually if they are relevant.",
                draft.at("/warnings/0").asText());
    }

    @Test void unreadableInputIsReportedAsAFileProblem() {
        CaseException error = assertThrows(CaseException.class, () -> extractor.extract(new byte[0], TestCatalogue::load));
        assertEquals(422, error.status());
        assertEquals(LocalCvFactExtractor.NO_SOURCE, error.code());
    }

    private static byte[] pdf(String... lines) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(50, 750);
                for (String line : lines) { content.showText(line); content.newLineAtOffset(0, -16); }
                content.endText();
            }
            document.save(output);
            return output.toByteArray();
        }
    }
}
