package fr.isep.simrecrut.assessment;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.*;
import fr.isep.simrecrut.entity.job.JobVersion;
import fr.isep.simrecrut.integration.pdf.CaseFileStore;
import fr.isep.simrecrut.service.assessment.*;
import fr.isep.simrecrut.mapper.assessment.CandidateCaseMapper.*;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.encryption.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

class CaseStorageTest {
    @TempDir Path temporary;
    final ObjectMapper json = new ObjectMapper();

    @Test void pdfPageEncryptionSizeAndPathBoundariesAreEnforced() throws Exception {
        CaseFileStore files = new CaseFileStore(temporary.toString());
        assertThrows(IllegalArgumentException.class, () -> files.validate("resume.pdf", pdf(21, false)));
        assertThrows(IllegalArgumentException.class, () -> files.validate("resume.pdf", pdf(1, true)));
        assertThrows(IllegalArgumentException.class, () -> files.validate("resume.pdf", new byte[10 * 1024 * 1024 + 1]));
        files.validate("resume.pdf", pdf(20, false));
        String id = "01AAAAAAAAAAAAAAAAAAAAAAAA";
        String path = files.stage(id, pdf(1, false));
        assertTrue(files.read(path).length > 0);
        assertThrows(java.io.IOException.class, () -> files.read("../outside.pdf"));
        files.removeCase(id); assertFalse(Files.exists(temporary.resolve(id)));
    }

    @Test void frozenFilesRequireMatchingChecksumsAndContainedPaths() throws Exception {
        Path rules = Files.createDirectory(temporary.resolve("rules"));
        byte[] rule = """
            {"catalogs":{"skillCodes":["X"],"roleFamilyCodes":["X"],"degreeLevelCodes":["X"],
            "subjectCodes":["X"],"languageCodes":["X"],"languageLevelCodes":["X"],"conditionCodes":["X"]}}
            """.getBytes(StandardCharsets.UTF_8);
        Files.write(rules.resolve("rule.json"), rule);
        JobVersion job = new JobVersion(); job.ruleStatus = "FROZEN"; job.matchingRuleVersionId = 1L;
        job.configPath = "rule.json"; job.configSha256 = CandidateCaseService.hash(rule);
        Protocol frozen = new Protocol(1, 1, "P", new BigDecimal("0.7"));
        CaseConfiguration configuration = new CaseConfiguration(json, rules.toString());
        assertNotNull(configuration.load(job, frozen));
        job.configSha256 = "0".repeat(64);
        assertThrows(CaseException.class, () -> configuration.load(job, frozen));
        job.configPath = "../outside.json";
        assertThrows(CaseException.class, () -> configuration.load(job, frozen));
    }

    private byte[] pdf(int pages, boolean encrypted) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            for (int i = 0; i < pages; i++) document.addPage(new PDPage());
            if (encrypted) document.protect(new StandardProtectionPolicy("owner-password", "user-password", new AccessPermission()));
            document.save(output); return output.toByteArray();
        }
    }
}
