package fr.isep.coursetests.ui;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import fr.isep.coursetests.support.Account;
import fr.isep.coursetests.support.Mailbox;
import fr.isep.coursetests.support.Settings;
import io.qameta.allure.Feature;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("UI: accounts")
class AccountUiTest extends BrowserTest {
    @Test
    @Feature("F1 Registration")
    @DisplayName("TC-F1-05 A visitor registers with the emailed code and signs in")
    void registersAndSignsIn() {
        Account account = Account.fresh();
        page.navigate("/register");
        page.getByPlaceholder("Enter a username").fill(account.username());
        page.getByPlaceholder("Enter your email address").fill(account.email());
        button("Send code").click();
        page.getByPlaceholder("6-digit code").fill(Mailbox.latestCode(account.email()));
        page.getByPlaceholder("Create a password").fill(account.password());
        page.getByPlaceholder("Confirm your password").fill(account.password());
        page.getByText("I have read the").click();
        button("Create account").click();
        assertThat(heading("Account created successfully")).isVisible();

        button("Go to sign in").click();
        signIn(account.username(), account.password());

        assertThat(page).hasURL(Pattern.compile("/candidate/resumes"));
    }

    @Test
    @Feature("F2 Sign-in and sign-out")
    @DisplayName("TC-F2-02 A wrong password shows an error and keeps the visitor on the page")
    void refusesAWrongPassword() {
        signIn(Account.fresh().username(), "Wrong-Pass-2026");

        assertThat(page.getByRole(AriaRole.ALERT)).containsText("Invalid username/email or password.");
        assertThat(page).hasURL(Pattern.compile("/login"));
    }

    @Test
    @Feature("F8 Job administration")
    @DisplayName("TC-F8-06 A candidate sees Access Denied on the administration page")
    void blocksACandidateFromAdministration() {
        signIn(Settings.CANDIDATE, Settings.CANDIDATE_PASSWORD);
        assertThat(page).hasURL(Pattern.compile("/candidate/resumes"));

        page.navigate("/admin/jobs");

        assertThat(heading("Access Denied")).isVisible();
    }

    @Test
    @Feature("F9 Interface language")
    @DisplayName("TC-F9-01 The chosen language is applied and kept after a reload")
    void keepsTheChosenLanguage() {
        page.navigate("/login");
        assertThat(heading("Welcome back")).isVisible();

        page.getByRole(AriaRole.COMBOBOX, new Page.GetByRoleOptions().setName("Interface language")).selectOption("fr");
        assertThat(heading("Bon retour")).isVisible();
        page.reload();

        assertThat(heading("Bon retour")).isVisible();
    }
}
