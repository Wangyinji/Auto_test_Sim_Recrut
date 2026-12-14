package fr.isep.simrecrut.integration.pdf;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

/** Read CV text from a PDF; pages without a text layer go through local Tesseract OCR. */
@Component
public final class CvPdfReader {
    public static final int MAX_BYTES = 10 * 1024 * 1024;
    private static final int MAX_TEXT = 500_000;

    public List<PdfPage> readPdf(byte[] content) throws IOException {
        if (content == null || content.length == 0 || content.length > MAX_BYTES) {
            throw new IllegalArgumentException("A non-empty resume up to 10 MiB is required.");
        }
        try (var pdf = Loader.loadPDF(content)) {
            if (pdf.isEncrypted() || pdf.getNumberOfPages() < 1 || pdf.getNumberOfPages() > 20) {
                throw new IllegalArgumentException("PDF must be unencrypted and at most 20 pages.");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            List<PdfPage> pages = new ArrayList<>();
            int total = 0;
            long started = System.nanoTime();
            for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
                long remaining = 120_000 - TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
                if (Thread.currentThread().isInterrupted() || remaining <= 0) {
                    throw new IOException("Extraction timed out or was cancelled.");
                }
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String text = stripper.getText(pdf);
                if (total + text.length() > MAX_TEXT) throw new IllegalArgumentException("Extracted text is too large.");
                boolean ocr = text.replaceAll("[^\\p{L}\\p{N}]", "").length() < 20;
                if (ocr) {
                    var box = pdf.getPage(page - 1).getCropBox();
                    float dpi = (float) Math.min(200, 72 * Math.sqrt(8_000_000.0 / Math.max(1, box.getWidth() * box.getHeight())));
                    var image = new PDFRenderer(pdf).renderImageWithDPI(page - 1, dpi);
                    remaining = 120_000 - TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
                    text = new TesseractOcr().read(image, remaining);
                }
                total += text.length();
                if (total > MAX_TEXT) throw new IllegalArgumentException("Extracted text is too large.");
                pages.add(new PdfPage(page, text, ocr));
            }
            if (total < 20) throw new IllegalArgumentException("PDF has no usable text after extraction. Use a readable scan or manual entry.");
            return pages;
        }
    }

    public record PdfPage(int number, String text, boolean ocr) { }
}
