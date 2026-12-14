package fr.isep.coursetests.api;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.junit.jupiter.api.Assertions.assertEquals;

import fr.isep.coursetests.support.Account;
import fr.isep.coursetests.support.Api;
import io.qameta.allure.Feature;
import io.restassured.path.json.JsonPath;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("API: CV and matching")
class MatchingApiTest {
    private static final String JOB = "Java Backend Developer";

    @Test
    @Feature("F4 CV upload and extraction")
    @DisplayName("TC-F4-01 The facts of a PDF are extracted")
    void extractsTheFacts() {
        String caseId = Api.reviewedCase(Api.candidate(), JOB);

        Api.draft(Api.candidate(), caseId).then().statusCode(200)
                .body("data.professional.skills.skillCode", hasItems("JAVA", "SQL", "SPRING_BOOT"))
                .body("data.professional.languages[0].languageCode", equalTo("EN"))
                .body("data.professional.languages[0].levelCode", equalTo("B2"))
                .body("data.professional.education[0].degreeLevelCode", equalTo("BACHELOR"));
    }

    @Test
    @Feature("F4 CV upload and extraction")
    @DisplayName("TC-F4-02 A text file renamed to .pdf is refused")
    void refusesAFileThatIsNotAPdf() {
        String caseId = newCase();
        Api.uploadCv(Api.candidate(), caseId, "cv.pdf", "This is not a PDF.".getBytes(StandardCharsets.UTF_8))
                .then().statusCode(400);
    }

    @Test
    @Feature("F4 CV upload and extraction")
    @DisplayName("TC-F4-03 A file over 10 MB is refused")
    void refusesALargeFile() {
        String caseId = newCase();
        Api.uploadCv(Api.candidate(), caseId, "cv.pdf", new byte[10 * 1024 * 1024 + 1]).then().statusCode(413)
                .body("message", equalTo("The PDF must be 10 MB or smaller."));
    }

    @Test
    @Feature("F5 CV review")
    @DisplayName("TC-F5-01 A confirmed CV is locked")
    void locksAConfirmedCv() {
        String caseId = Api.reviewedCase(Api.candidate(), JOB);
        Api.confirm(Api.candidate(), caseId).then().statusCode(200);

        Api.confirm(Api.candidate(), caseId, 99).then().statusCode(409);
        Api.draft(Api.candidate(), caseId).then().statusCode(409);
    }

    @Test
    @Feature("F5 CV review")
    @DisplayName("TC-F5-02 Another candidate cannot open the case")
    void hidesACaseFromOtherCandidates() {
        String caseId = newCase();
        Account other = Api.registered();

        Api.as(Api.token(other.username(), other.password())).get("/candidate/cases/" + caseId + "/status")
                .then().statusCode(404);
    }

    /**
     * Expected scores, worked out by hand from the weights of each job and the sample CV:
     * Java Backend Developer: skills 3/4 x 40 + experience 25 + education 15 + languages 10 + projects 10 = 90.
     * Software Test Engineer: skills 2/4 x 40 + experience 30 + education 10 + languages 1/2 x 20 = 70, the limit.
     * DevOps Engineer: skills 0/4 x 60 + experience 30 + projects 0 x 10 = 30, and Linux and Docker are mandatory.
     */
    @ParameterizedTest(name = "{0}: {1}, {2}")
    @CsvSource({"Java Backend Developer, 90, Accept", "Software Test Engineer, 70, Accept", "DevOps Engineer, 30, Reject"})
    @Feature("F7 Matching score")
    @DisplayName("TC-F7-01 The score and decision follow the weights")
    void calculatesTheScore(String job, double score, String decision) {
        String caseId = Api.reviewedCase(Api.candidate(), job);
        Api.confirm(Api.candidate(), caseId).then().statusCode(200);
        Api.run(Api.candidate(), caseId);

        JsonPath result = Api.results(Api.candidate(), caseId).then().statusCode(200).extract().jsonPath();

        assertEquals(score, result.getDouble("data.objective.displayScore"), 0.001);
        assertEquals(decision, result.getString("data.objective.decision"));
    }

    @Test
    @Feature("F7 Matching score")
    @DisplayName("TC-F7-02 The result explains strengths and gaps")
    void explainsTheResult() {
        String caseId = Api.reviewedCase(Api.candidate(), JOB);
        Api.confirm(Api.candidate(), caseId).then().statusCode(200);
        Api.run(Api.candidate(), caseId);

        Api.results(Api.candidate(), caseId).then().statusCode(200)
                .body("data.objective.strengths", hasItem("Experience assessed requirements are fully met."))
                .body("data.objective.gaps", hasItem("Skills assessed requirements are partially met."));
    }

    @Test
    @Feature("F7 Matching score")
    @DisplayName("TC-F7-03 There is no result before the CV is confirmed")
    void refusesAnEarlyResult() {
        Api.results(Api.candidate(), newCase()).then().statusCode(409);
    }

    private String newCase() { return Api.createCase(Api.candidate(), Api.publishedVersion(JOB)); }
}
