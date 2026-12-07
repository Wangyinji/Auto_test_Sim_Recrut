package fr.isep.simrecrut.integration.pdf;

import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.PDFTextStripperByArea;
import org.apache.pdfbox.text.TextPosition;

/** Recover section order locally; PDF content streams can paint all headings before their bodies. */
final class CvSectionReadingOrder {
    private record Heading(float x) { }

    static List<CvProfileExtractor.Line> read(byte[] bytes, List<LocalResumeCleaner.PdfPage> pages,
            Predicate<String> isHeading) throws IOException {
        List<CvProfileExtractor.Line> result = new ArrayList<>();
        try (PDDocument pdf = Loader.loadPDF(bytes)) {
            for (var source : pages) {
                var page = pdf.getPage(source.number() - 1);
                if (source.ocr() || page.getRotation() != 0) {
                    add(result, source.number(), source.text());
                    continue;
                }
                int width = (int) Math.ceil(page.getCropBox().getWidth());
                // Invalid or extreme page geometry must not allocate an unbounded scan buffer.
                if (width < 100 || width > 2000) {
                    add(result, source.number(), source.text());
                    continue;
                }
                boolean[] ink = new boolean[width];
                List<Heading> headings = new ArrayList<>();
                var reader = new PDFTextStripper() {
                    @Override protected void writeString(String text, List<TextPosition> positions) throws IOException {
                        for (var p : positions) if (!p.getUnicode().isBlank()) {
                            int start = Math.max(0, (int) Math.floor(p.getXDirAdj()));
                            int end = Math.min(width, (int) Math.ceil(p.getXDirAdj() + p.getWidthDirAdj()));
                            for (int x = start; x < end; x++) ink[x] = true;
                        }
                        if (!positions.isEmpty() && isHeading.test(text.strip())) {
                            headings.add(new Heading(positions.get(0).getXDirAdj()));
                        }
                        super.writeString(text, positions);
                    }
                };
                reader.setStartPage(source.number()); reader.setEndPage(source.number());
                reader.getText(pdf);
                int bestStart = 0, bestLength = 0;
                for (int x = width / 5; x < width * 3 / 5;) {
                    if (ink[x]) { x++; continue; }
                    int start = x;
                    while (x < width * 3 / 5 && !ink[x]) x++;
                    if (x - start > bestLength) { bestStart = start; bestLength = x - start; }
                }
                int split = bestStart + bestLength / 2;
                long left = headings.stream().filter(h -> h.x() < split).count();
                long right = headings.size() - left;
                if (bestLength >= Math.max(8, width / 80) && left >= 2 && right >= 2) {
                    var regions = new PDFTextStripperByArea();
                    regions.setSortByPosition(true);
                    float height = page.getCropBox().getHeight();
                    regions.addRegion("left", new Rectangle2D.Float(0, 0, split, height));
                    regions.addRegion("right", new Rectangle2D.Float(split, 0, width - split, height));
                    regions.extractRegions(page);
                    result.add(new CvProfileExtractor.Line(source.number(), "", true));
                    add(result, source.number(), regions.getTextForRegion("left"));
                    result.add(new CvProfileExtractor.Line(source.number(), "", true));
                    add(result, source.number(), regions.getTextForRegion("right"));
                } else {
                    // A single column still needs visual order rather than painting order.
                    reader.setSortByPosition(true);
                    add(result, source.number(), reader.getText(pdf));
                }
            }
        }
        return result;
    }

    private static void add(List<CvProfileExtractor.Line> lines, int page, String text) {
        for (String line : text.split("\\R")) lines.add(new CvProfileExtractor.Line(page, line));
    }
    private CvSectionReadingOrder() { }
}
