package fr.isep.coursetests.support;

import static io.restassured.RestAssured.given;

import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Small client for the REST API. Methods return the raw response so each test makes its own checks. */
public final class Api {
    private static String candidateToken;
    private static String adminToken;

    private Api() { }

    public static RequestSpecification guest() { return guest("en"); }

    public static RequestSpecification guest(String language) {
        return given().baseUri(Settings.API).header("Accept-Language", language).contentType(ContentType.JSON);
    }

    public static RequestSpecification as(String token) { return guest().header("Authorization", "Bearer " + token); }

    /** Every write operation needs a unique key. */
    public static RequestSpecification write(String token) {
        return as(token).header("Idempotency-Key", UUID.randomUUID().toString());
    }

    // Accounts

    public static Response login(String identifier, String password) {
        return guest().body(Map.of("identifier", identifier, "password", password)).post("/auth/login");
    }

    public static String token(String identifier, String password) {
        return login(identifier, password).then().statusCode(200).extract().path("data.accessToken");
    }

    /** One shared session for the seeded candidate, because sign-ins are limited per account. */
    public static synchronized String candidate() {
        if (candidateToken == null) candidateToken = token(Settings.CANDIDATE, Settings.CANDIDATE_PASSWORD);
        return candidateToken;
    }

    public static synchronized String admin() {
        if (adminToken == null) adminToken = token(Settings.ADMIN, Settings.ADMIN_PASSWORD);
        return adminToken;
    }

    public static String requestCode(String email) {
        return guest().body(Map.of("email", email)).post("/auth/registration/code")
                .then().statusCode(200).extract().path("data.challengeId");
    }

    public static Response register(Account account, String challengeId, String code) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", account.username());
        body.put("email", account.email());
        body.put("password", account.password());
        body.put("passwordConfirmation", account.password());
        body.put("accountType", "CANDIDATE");
        body.put("challengeId", challengeId);
        body.put("emailCode", code);
        body.put("agreedToTerms", true);
        return guest().body(body).post("/auth/register");
    }

    public static Account registered() {
        Account account = Account.fresh();
        String challenge = requestCode(account.email());
        register(account, challenge, Mailbox.latestCode(account.email())).then().statusCode(201);
        return account;
    }

    // Simulations

    public static String publishedVersion(String title) {
        String version = guest().queryParam("pageSize", 100).get("/candidate/jobs").then().statusCode(200)
                .extract().path("data.items.find { it.title == '" + title + "' }.jobVersionId");
        if (version == null) throw new AssertionError("The job is not published: " + title);
        return version;
    }

    public static String createCase(String token, String jobVersionId) {
        return write(token).body(Map.of("jobVersionId", jobVersionId)).post("/candidate/cases")
                .then().statusCode(201).extract().path("data.caseId");
    }

    public static Response uploadCv(String token, String caseId, String filename, byte[] content) {
        return write(token).contentType(ContentType.MULTIPART)
                .multiPart("file", filename, content, "application/pdf").post("/candidate/cases/" + caseId + "/cv");
    }

    public static void waitForStatus(String token, String caseId, String expected) {
        Wait.until("status " + expected, () -> {
            String status = as(token).get("/candidate/cases/" + caseId + "/status")
                    .then().statusCode(200).extract().path("data.processingStatus");
            if (status.startsWith("FAILED") && !expected.equals(status)) {
                throw new AssertionError("Expected " + expected + " but the case is " + status);
            }
            return expected.equals(status) ? status : null;
        });
    }

    public static Response draft(String token, String caseId) {
        return as(token).get("/candidate/cases/" + caseId + "/draft");
    }

    public static Response confirm(String token, String caseId) {
        Number revision = draft(token, caseId).then().statusCode(200).extract().path("data.revision");
        return confirm(token, caseId, revision.longValue());
    }

    public static Response confirm(String token, String caseId, long revision) {
        return write(token).body(Map.of("revision", revision, "confirmed", true))
                .post("/candidate/cases/" + caseId + "/confirm");
    }

    public static Response results(String token, String caseId) {
        return as(token).get("/candidate/cases/" + caseId + "/results");
    }

    /** Uploads the sample CV for a published job and stops when it is ready to review. */
    public static String reviewedCase(String token, String jobTitle) {
        String caseId = createCase(token, publishedVersion(jobTitle));
        try {
            uploadCv(token, caseId, "cv.pdf", java.nio.file.Files.readAllBytes(Settings.sampleCv()))
                    .then().statusCode(202);
        } catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
        waitForStatus(token, caseId, "REVIEW_REQUIRED");
        return caseId;
    }

    public static void run(String token, String caseId) {
        write(token).body(Map.of()).post("/candidate/cases/" + caseId + "/run").then().statusCode(202);
        waitForStatus(token, caseId, "AUTOMATED_COMPLETE");
    }

    // Job administration. The revision grows by one after each saved change.

    public static String createJob(String title) {
        return write(admin()).body(Map.of("title", title, "description", "Java is required."))
                .post("/admin/jobs").then().statusCode(201).extract().path("data.jobId");
    }

    public static Response requireJava(String jobId, long revision) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("criterionType", "SKILLS");
        row.put("requirementCode", "JAVA_SKILL");
        row.put("payload", Map.of("assessedSkillCodes", List.of("JAVA")));
        row.put("assessmentIncluded", true);
        row.put("mandatory", true);
        row.put("publicVisible", true);
        row.put("reviewed", true);
        row.put("evidenceExcerpt", "Java is required.");
        row.put("evidenceLocation", "Description");
        row.put("warnings", List.of());
        return write(admin()).body(Map.of("revision", revision, "requirements", List.of(row)))
                .put("/admin/jobs/" + jobId + "/requirements");
    }

    public static Response skillsWeight(String jobId, long revision, double weight) {
        return write(admin()).body(Map.of("revision", revision, "activeCriteria", List.of("SKILLS"),
                "weights", Map.of("skills", weight, "experience", 0, "education", 0, "languages", 0, "projects", 0)))
                .put("/admin/jobs/" + jobId + "/weights");
    }

    public static Response publish(String jobId, long revision) {
        return write(admin()).body(Map.of("revision", revision)).post("/admin/jobs/" + jobId + "/publish");
    }

    public static List<String> publishedTitles() {
        return guest().queryParam("pageSize", 100).get("/candidate/jobs").then().statusCode(200)
                .extract().path("data.items.title");
    }
}
