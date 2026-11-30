package fr.isep.simrecrut.workspace;

import java.io.ByteArrayOutputStream;
import java.util.Base64;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/** Small readable PDFs for library tests, since the CV library accepts PDF uploads only. */
final class TestPdf {
    private TestPdf() { }

    /** One page with a "Skills" heading followed by the given line; distinct lines give distinct files. */
    static byte[] bytes(String line) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(50, 750);
                content.showText("Skills");
                content.newLineAtOffset(0, -16);
                content.showText(line);
                content.endText();
            }
            document.save(output);
            return output.toByteArray();
        }
    }

    static String base64(String line) throws Exception {
        return Base64.getEncoder().encodeToString(bytes(line));
    }
}
