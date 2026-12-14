package fr.isep.coursetests.bdd;

import static org.junit.jupiter.api.Assertions.assertEquals;

import fr.isep.coursetests.support.Account;
import fr.isep.coursetests.support.Api;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import java.util.UUID;

/** Cucumber creates a new instance for each scenario, so scenarios share no state. */
public class RecruitmentSteps {
    private String caseId;
    private Account account;
    private String jobTitle;
    private String jobId;
    private long revision;
    private Response weights;

    @Given("a candidate has uploaded the sample CV for the job {string}")
    public void uploadedCv(String job) { caseId = Api.reviewedCase(Api.candidate(), job); }

    @When("the candidate confirms the CV and runs the simulation")
    public void confirmsAndRuns() {
        Api.confirm(Api.candidate(), caseId).then().statusCode(200);
        Api.run(Api.candidate(), caseId);
    }

    @Then("the matching score is {int} and the decision is {string}")
    public void checksTheResult(int score, String decision) {
        JsonPath result = Api.results(Api.candidate(), caseId).then().statusCode(200).extract().jsonPath();
        assertEquals(score, result.getDouble("data.objective.displayScore"), 0.001);
        assertEquals(decision, result.getString("data.objective.decision"));
    }

    @Given("a registered candidate")
    public void registeredCandidate() { account = Api.registered(); }

    @When("the candidate enters a wrong password {int} times")
    public void entersWrongPasswords(int times) {
        for (int attempt = 0; attempt < times; attempt++) Api.login(account.username(), "Wrong-Pass-2026");
    }

    @Then("the correct password is refused because the sign-in is locked")
    public void signInIsLocked() { Api.login(account.username(), account.password()).then().statusCode(429); }

    @Given("an administrator has a draft job that requires Java")
    public void draftJob() {
        jobTitle = "QA scenario " + UUID.randomUUID().toString().substring(0, 8);
        jobId = Api.createJob(jobTitle);
        Api.requireJava(jobId, 1).then().statusCode(200);
        revision = 2;
    }

    @When("the administrator gives skills a weight of {int}%")
    public void setsTheWeight(int percent) {
        weights = Api.skillsWeight(jobId, revision, percent / 100.0);
        if (weights.statusCode() == 200) revision++;
    }

    @Then("the weights are {word}")
    public void checksTheWeights(String answer) { assertEquals(answer.equals("accepted") ? 200 : 400, weights.statusCode()); }

    @Then("^the job is (visible|not visible) for candidates after a publication request$")
    public void checksTheVisibility(String visibility) {
        boolean visible = visibility.equals("visible");
        Api.publish(jobId, revision).then().statusCode(visible ? 200 : 409);
        assertEquals(visible, Api.publishedTitles().contains(jobTitle));
    }
}
