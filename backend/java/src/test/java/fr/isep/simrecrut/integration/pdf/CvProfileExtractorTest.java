package fr.isep.simrecrut.integration.pdf;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.JsonNode;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.junit.jupiter.api.Test;

class CvProfileExtractorTest {
    private static final String CV = String.join("\n",
            "Marie DUPONT",
            "Software engineer",
            "marie.dupont@example.test | +33 6 12 34 56 78 | linkedin.com/in/marie-dupont",
            "github.com/mdupont",
            "12 rue de Vaugirard, 75006 Paris, France",
            "Nationality: French",
            "Experience",
            "Backend developer 2019 - 2021",
            "Certifications",
            "AWS Certified Cloud Practitioner",
            "Interests",
            "• Chess",
            "• Trail running",
            "Volunteering: Red Cross first-aid volunteer",
            "Skills",
            "Java, Spring");

    private static Map<String, String> personal(JsonNode result) {
        Map<String, String> values = new HashMap<>();
        result.path("personal").forEach(item -> values.put(item.path("fieldCode").asText(), item.path("value").asText()));
        return values;
    }

    @Test void extractsTheHeaderContactDetailsAndCatchAllSections() {
        JsonNode result = new CvProfileExtractor().extract(CV);
        Map<String, String> values = personal(result);
        assertEquals("Marie DUPONT", values.get("FULL_NAME"));
        assertEquals("Marie", values.get("FIRST_NAME"));
        assertEquals("DUPONT", values.get("LAST_NAME"));
        assertEquals("marie.dupont@example.test", values.get("EMAIL"));
        assertEquals("+33 6 12 34 56 78", values.get("PHONE"));
        assertEquals("linkedin.com/in/marie-dupont", values.get("LINKEDIN"));
        assertEquals("github.com/mdupont", values.get("GITHUB"));
        assertTrue(values.get("ADDRESS").contains("75006 Paris"));
        assertEquals("France", values.get("COUNTRY"));
        assertEquals("French", values.get("NATIONALITY"));
        List<String> other = new java.util.ArrayList<>();
        result.path("other").forEach(item -> other.add(item.path("categoryCode").asText() + ":" + item.path("value").asText()));
        assertEquals(List.of("CERTIFICATION:AWS Certified Cloud Practitioner", "INTEREST:Chess", "INTEREST:Trail running",
                "VOLUNTEERING:Red Cross first-aid volunteer"), other);
        assertFalse(other.stream().anyMatch(value -> value.contains("Java") || value.contains("Backend")));
    }

    @Test void offlineDatasetCleanerNeverAddsPersonalGroups() throws Exception {
        byte[] text = CV.getBytes(StandardCharsets.UTF_8);
        assertFalse(new LocalResumeCleaner().clean("resume.txt", text).path("professional").has("personal"));
        assertEquals("Marie DUPONT", personal(new CvProfileExtractor().extract(CV)).get("FULL_NAME"));
    }

    @Test void sectionBodiesFollowTheirVisualHeadingsInTwoColumnPdfs() throws Exception {
        try (var pdf = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(); pdf.addPage(page);
            try (var stream = new PDPageContentStream(pdf, page)) {
                // Match layout-editor PDFs that draw every heading before drawing any body text.
                text(stream, 40, 740, "Languages"); text(stream, 40, 670, "Interests");
                text(stream, 40, 590, "Volunteering");
                text(stream, 300, 740, "Education"); text(stream, 300, 670, "Skills");
                text(stream, 300, 590, "Projects");
                text(stream, 300, 780, "Taylor Quinn"); text(stream, 300, 765, "Professional summary");
                text(stream, 40, 710, "French professional proficiency");
                text(stream, 40, 640, "Chess"); text(stream, 40, 560, "Sports club");
                text(stream, 300, 710, "Bachelor"); text(stream, 300, 640, "Java");
                text(stream, 300, 560, "Built Java application");
            }
            pdf.save(bytes); byte[] content = bytes.toByteArray();
            var profile = new CvProfileExtractor().extract(new LocalResumeCleaner().readPdf(content), content);
            assertEquals(2, profile.path("other").size());
            assertEquals("INTEREST", profile.at("/other/0/categoryCode").asText());
            assertEquals("Chess", profile.at("/other/0/value").asText());
            assertEquals("VOLUNTEERING", profile.at("/other/1/categoryCode").asText());
            assertEquals("Sports club", profile.at("/other/1/value").asText());
        }
    }

    @Test void singleColumnSectionsUseVisualOrderWithoutMixingTheirBodies() throws Exception {
        try (var pdf = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(); pdf.addPage(page);
            try (var stream = new PDPageContentStream(pdf, page)) {
                text(stream, 40, 740, "Interests"); text(stream, 40, 650, "Volunteering");
                text(stream, 40, 710, "Chess"); text(stream, 40, 620, "Sports club");
            }
            pdf.save(bytes); byte[] content = bytes.toByteArray();
            var profile = new CvProfileExtractor().extract(new LocalResumeCleaner().readPdf(content), content);
            assertEquals("INTEREST", profile.at("/other/0/categoryCode").asText());
            assertEquals("VOLUNTEERING", profile.at("/other/1/categoryCode").asText());
        }
    }

    private static void text(PDPageContentStream stream, float x, float y, String value) throws Exception {
        stream.beginText(); stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
        stream.newLineAtOffset(x, y); stream.showText(value); stream.endText();
    }

    @Test void pdfPhotoIsExtractedAndAbsenceIsReported() throws Exception {
        try (var pdf = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            pdf.addPage(page);
            BufferedImage portrait = new BufferedImage(120, 150, BufferedImage.TYPE_INT_RGB);
            var graphics = portrait.createGraphics();
            graphics.setColor(Color.ORANGE);
            graphics.fillRect(0, 0, 120, 150);
            graphics.dispose();
            var image = LosslessFactory.createFromImage(pdf, portrait);
            try (var stream = new PDPageContentStream(pdf, page)) {
                stream.drawImage(image, 450, 650, 90, 112);
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                stream.newLineAtOffset(30, 700);
                stream.showText("Jean Martin");
                stream.newLineAtOffset(0, -20);
                stream.showText("Technical skills: Java and Docker");
                stream.endText();
            }
            pdf.save(bytes);
            byte[] content = bytes.toByteArray();
            var profile = new CvProfileExtractor().extract(new LocalResumeCleaner().readPdf(content), content);
            JsonNode photo = null;
            for (JsonNode item : profile.path("personal")) {
                if (item.path("fieldCode").asText().equals("PHOTO")) photo = item;
            }
            assertNotNull(photo);
            assertEquals("YES", photo.path("value").asText());
            assertFalse(photo.path("imageBase64").asText().isBlank());
            assertEquals("Jean Martin", personal(profile).get("FULL_NAME"));
        }
        try (var pdf = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            pdf.addPage(new PDPage());
            pdf.save(bytes);
            assertNull(CvProfileExtractor.photo(bytes.toByteArray()));
        }
    }
}
