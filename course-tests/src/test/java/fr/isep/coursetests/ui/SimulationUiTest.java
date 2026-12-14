package fr.isep.coursetests.ui;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.assertions.LocatorAssertions;
import com.microsoft.playwright.options.AriaRole;
import fr.isep.coursetests.support.Settings;
import io.qameta.allure.Feature;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("UI: jobs and simulation")
class SimulationUiTest extends BrowserTest {
    @Test
    @Feature("F6 Job search")
    @DisplayName("TC-F6-03 A visitor searches the jobs and clears an empty search")
    void searchesJobs() {
        page.navigate("/candidate/jobs");
        Locator search = page.getByLabel("Search jobs");
        search.fill("devops");
        assertThat(page.getByRole(AriaRole.ARTICLE)).hasCount(1);
        assertThat(heading("DevOps Engineer")).isVisible();

        search.fill("no such job");
        assertThat(page.getByText("No matching jobs found")).isVisible();
        button("Clear Filters").click();

        // Other tests publish jobs, so a preset job may be on a later page of the full list.
        assertThat(search).hasValue("");
        assertThat(page.getByRole(AriaRole.ARTICLE).nth(1)).isVisible();
    }

    @Test
    @Feature("F7 Matching score")
    @DisplayName("TC-F7-04 A candidate goes from a job to the result")
    void completesASimulation() {
        signIn(Settings.CANDIDATE, Settings.CANDIDATE_PASSWORD);
        assertThat(page).hasURL(Pattern.compile("/candidate/resumes"));
        page.navigate("/candidate/jobs");
        page.getByLabel("Search jobs").fill("Java Backend");
        page.getByRole(AriaRole.ARTICLE, new Page.GetByRoleOptions().setName("Java Backend Developer"))
                .getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("View Details")).click();
        button("Start Simulation").click();

        button("Upload a new CV").click();
        page.getByLabel("Choose a PDF CV").setInputFiles(Settings.sampleCv());
        button("Upload and Extract").click();
        // The page opens the review by itself when the extraction ends.
        assertThat(heading("Confirm your CV information")).isVisible(slow());

        page.getByText("I have reviewed my CV information.").click();
        button("Confirm and Continue").click();
        button("Run Simulation").click();
        assertThat(button("View Results")).isVisible(slow());
        button("View Results").click();

        Locator score = page.getByRole(AriaRole.ARTICLE, new Page.GetByRoleOptions().setName("Matching score"));
        assertThat(score).containsText("Accept");
        assertThat(score.locator("strong")).hasText("90");
        assertThat(page.getByText("Skills assessed requirements are partially met.")).isVisible();
    }

    @Test
    @Feature("F8 Job administration")
    @DisplayName("TC-F8-07 An administrator creates a draft and finds it in the list")
    void createsADraft() {
        String title = "QA draft " + UUID.randomUUID().toString().substring(0, 8);
        signIn(Settings.ADMIN, Settings.ADMIN_PASSWORD);
        assertThat(heading("Job Management")).isVisible();
        button("Create New Job").click();
        page.getByLabel("Job title", new Page.GetByLabelOptions().setExact(true)).fill(title);
        page.getByLabel("Job description", new Page.GetByLabelOptions().setExact(true)).fill("Java is required.");
        button("Create Draft").click();
        assertThat(heading("Job Configuration Wizard")).isVisible();

        page.navigate("/admin/jobs");
        page.getByLabel("Search managed jobs").fill(title);

        Locator row = page.getByRole(AriaRole.ROW).filter(new Locator.FilterOptions().setHasText(title));
        assertThat(row).hasCount(1);
        assertThat(row).containsText("Draft");
    }

    /** Extraction and scoring run in the background, so these checks may take longer. */
    private LocatorAssertions.IsVisibleOptions slow() {
        return new LocatorAssertions.IsVisibleOptions().setTimeout(45_000);
    }
}
