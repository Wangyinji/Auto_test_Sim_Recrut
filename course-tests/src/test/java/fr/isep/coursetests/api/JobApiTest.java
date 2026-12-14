package fr.isep.coursetests.api;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.isep.coursetests.support.Api;
import io.qameta.allure.Feature;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("API: jobs")
class JobApiTest {
    @Test
    @Feature("F6 Job search")
    @DisplayName("TC-F6-01 A visitor sees published jobs but no draft")
    void hidesDrafts() {
        String draft = title();
        Api.createJob(draft);

        assertTrue(Api.publishedTitles().contains("Java Backend Developer"));
        assertFalse(Api.publishedTitles().contains(draft));
    }

    @Test
    @Feature("F6 Job search")
    @DisplayName("TC-F6-02 The keyword filters the jobs")
    void searchesByKeyword() {
        Api.guest().queryParam("keyword", "devops").get("/candidate/jobs").then().statusCode(200)
                .body("data.items.title", contains("DevOps Engineer"));
    }

    @Test
    @Feature("F8 Job administration")
    @DisplayName("TC-F8-01 Only an administrator can open job administration")
    void refusesOtherUsers() {
        Api.guest().get("/admin/jobs").then().statusCode(401);
        Api.as(Api.candidate()).get("/admin/jobs").then().statusCode(403);
        Api.as(Api.admin()).get("/admin/jobs").then().statusCode(200);
    }

    @Test
    @Feature("F8 Job administration")
    @DisplayName("TC-F8-02 Weights must total 100%")
    void refusesIncompleteWeights() {
        String jobId = Api.createJob(title());
        Api.requireJava(jobId, 1).then().statusCode(200);

        Api.skillsWeight(jobId, 2, 0.9).then().statusCode(400);
        Api.skillsWeight(jobId, 2, 1).then().statusCode(200);
    }

    @Test
    @Feature("F8 Job administration")
    @DisplayName("TC-F8-03 A job without reviewed requirements cannot be published")
    void refusesAnIncompleteJob() {
        String jobId = Api.createJob(title());
        Api.skillsWeight(jobId, 1, 1).then().statusCode(200);

        Api.publish(jobId, 2).then().statusCode(409)
                .body("data.errors.code", hasItem("MISSING_AREA"));
    }

    @Test
    @Feature("F8 Job administration")
    @DisplayName("TC-F8-04 A published version is visible and cannot be changed")
    void publishesAReadOnlyVersion() {
        String title = title();
        String jobId = Api.createJob(title);
        Api.requireJava(jobId, 1).then().statusCode(200);
        Api.skillsWeight(jobId, 2, 1).then().statusCode(200);

        Api.publish(jobId, 3).then().statusCode(200);

        assertTrue(Api.publishedTitles().contains(title));
        Api.skillsWeight(jobId, 4, 1).then().statusCode(409);
    }

    @Test
    @Feature("F8 Job administration")
    @DisplayName("TC-F8-05 A save based on an old revision is refused")
    void refusesAnOldRevision() {
        String jobId = Api.createJob(title());
        Map<String, Object> change = Map.of("title", title(), "description", "Java is required.", "revision", 1);
        Api.write(Api.admin()).body(change).put("/admin/jobs/" + jobId).then().statusCode(200);

        Api.write(Api.admin()).body(change).put("/admin/jobs/" + jobId).then().statusCode(409);
    }

    private String title() { return "QA job " + UUID.randomUUID().toString().substring(0, 8); }
}
