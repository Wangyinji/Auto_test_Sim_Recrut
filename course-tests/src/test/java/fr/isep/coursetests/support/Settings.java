package fr.isep.coursetests.support;

import java.nio.file.Files;
import java.nio.file.Path;

/** Addresses of the running application. The defaults match deploy/compose.yaml. */
public final class Settings {
    public static final String API = value("COURSE_API_URL", "http://127.0.0.1:18081") + "/api/v1";
    public static final String WEB = value("COURSE_WEB_URL", "http://127.0.0.1:18088");
    public static final String MAIL = value("COURSE_MAIL_URL", "http://127.0.0.1:18026") + "/api/v1";

    /** Accounts created by db/testdata/R__test_accounts.sql in the local and CI environments only. */
    public static final String ADMIN = "test_admin";
    public static final String ADMIN_PASSWORD = "Admin-Test-2026";
    public static final String CANDIDATE = "test_candidate";
    public static final String CANDIDATE_PASSWORD = "Candidate-Test-2026";

    private Settings() { }

    /** The fictional CV of the repository: Java, SQL, Spring Boot, 3 years, Bachelor, English B2, one API project. */
    public static Path sampleCv() {
        for (String base : new String[] {"..", "."}) {
            Path file = Path.of(base, "docs", "demo", "demo-resume-fictional.pdf");
            if (Files.isRegularFile(file)) return file.toAbsolutePath().normalize();
        }
        throw new IllegalStateException("The sample CV was not found. Run the tests from the repository.");
    }

    private static String value(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
