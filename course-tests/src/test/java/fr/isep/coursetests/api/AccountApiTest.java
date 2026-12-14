package fr.isep.coursetests.api;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThan;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.isep.coursetests.support.Account;
import fr.isep.coursetests.support.Api;
import fr.isep.coursetests.support.Mailbox;
import io.qameta.allure.Feature;
import io.restassured.response.Response;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("API: accounts")
class AccountApiTest {
    @Test
    @Feature("F1 Registration")
    @DisplayName("TC-F1-01 The emailed code creates a candidate account")
    void registersWithTheEmailedCode() {
        Account account = Account.fresh();
        String challenge = Api.requestCode(account.email());

        Api.register(account, challenge, Mailbox.latestCode(account.email())).then().statusCode(201)
                .body("data.username", equalTo(account.username()));

        Api.as(Api.token(account.username(), account.password())).get("/auth/me").then().statusCode(200)
                .body("data.email", equalTo(account.email())).body("data.roles", contains("CANDIDATE"));
    }

    @Test
    @Feature("F1 Registration")
    @DisplayName("TC-F1-02 A wrong code is refused and creates no account")
    void refusesAWrongCode() {
        Account account = Account.fresh();
        String challenge = Api.requestCode(account.email());
        String wrong = Mailbox.latestCode(account.email()).equals("000000") ? "111111" : "000000";

        Api.register(account, challenge, wrong).then().statusCode(400);

        Api.login(account.username(), account.password()).then().statusCode(401);
    }

    @ParameterizedTest(name = "{0} characters")
    @ValueSource(ints = {11, 129})
    @Feature("F1 Registration")
    @DisplayName("TC-F1-03 A password outside 12 to 128 characters is refused")
    void refusesAPasswordOutsideTheLimits(int length) {
        Account account = Account.fresh().withPassword("a".repeat(length));
        // The password is checked before the code, so no email is needed here.
        Api.register(account, "00000000-0000-0000-0000-000000000000", "123456").then().statusCode(400)
                .body("message", equalTo(length < 12 ? "Use at least 12 characters." : "This password is too long."));
    }

    @Test
    @Feature("F1 Registration")
    @DisplayName("TC-F1-04 A username can be used only once")
    void refusesAnExistingUsername() {
        Account first = Api.registered();
        Account second = new Account(first.username(), Account.fresh().email(), first.password());
        String challenge = Api.requestCode(second.email());

        Api.register(second, challenge, Mailbox.latestCode(second.email())).then().statusCode(409);
    }

    @Test
    @Feature("F2 Sign-in and sign-out")
    @DisplayName("TC-F2-01 Sign-in accepts the username and the email")
    void signsInWithUsernameOrEmail() {
        Account account = Api.registered();

        Api.login(account.username(), account.password()).then().statusCode(200);
        Api.login(account.email(), account.password()).then().statusCode(200);
    }

    @Test
    @Feature("F2 Sign-in and sign-out")
    @DisplayName("TC-F2-03 Five wrong passwords lock the sign-in")
    void locksAfterFiveWrongPasswords() {
        Account account = Api.registered();
        for (int attempt = 1; attempt <= 4; attempt++) {
            Api.login(account.username(), "Wrong-Pass-2026").then().statusCode(401);
        }
        Api.login(account.username(), "Wrong-Pass-2026").then().statusCode(429);

        Response correct = Api.login(account.username(), account.password());

        correct.then().statusCode(429);
        int seconds = Integer.parseInt(correct.header("Retry-After"));
        assertTrue(seconds > 840 && seconds <= 900, "The lock lasts 15 minutes, but Retry-After was " + seconds);
    }

    @Test
    @Feature("F2 Sign-in and sign-out")
    @DisplayName("TC-F2-04 The session is refused after sign-out")
    void endsTheSessionAtSignOut() {
        Account account = Api.registered();
        String token = Api.token(account.username(), account.password());

        Api.as(token).post("/auth/logout").then().statusCode(200);

        Api.as(token).get("/auth/me").then().statusCode(401);
    }

    @Test
    @Feature("F3 Password recovery")
    @DisplayName("TC-F3-01 A reset changes the password and ends the old session")
    void resetsThePassword() {
        Account account = Api.registered();
        String oldSession = Api.token(account.username(), account.password());
        int earlier = Mailbox.count(account.email());
        String challenge = requestReset(account.email()).then().statusCode(200).extract().path("data.challengeId");
        String code = Mailbox.codeAfter(account.email(), earlier);

        Api.guest().body(Map.of("email", account.email(), "challengeId", challenge, "emailCode", code,
                "password", "Second-Pass-2026", "passwordConfirmation", "Second-Pass-2026"))
                .post("/auth/password-reset").then().statusCode(200).body("data.passwordUpdated", equalTo(true));

        Api.as(oldSession).get("/auth/me").then().statusCode(401);
        Api.login(account.username(), account.password()).then().statusCode(401);
        Api.login(account.username(), "Second-Pass-2026").then().statusCode(200);
    }

    @Test
    @Feature("F3 Password recovery")
    @DisplayName("TC-F3-02 The answer does not reveal whether an email has an account")
    void doesNotRevealAccounts() {
        Response known = requestReset(Api.registered().email());
        Response unknown = requestReset(Account.fresh().email());

        known.then().statusCode(200).body("data.expiresInSeconds", greaterThan(0));
        unknown.then().statusCode(200).body("data.expiresInSeconds", greaterThan(0));
        assertEquals(known.<String>path("message"), unknown.path("message"));
        assertEquals(known.<Map<String, ?>>path("data").keySet(), unknown.<Map<String, ?>>path("data").keySet());
    }

    @Test
    @Feature("F9 Interface language")
    @DisplayName("TC-F9-02 API errors follow the requested language")
    void translatesErrors() {
        String email = Account.fresh().email();
        Api.login(email, "Wrong-Pass-2026").then().statusCode(401)
                .body("message", equalTo("Invalid username/email or password."));
        Api.guest().header("Accept-Language", "fr").body(Map.of("identifier", email, "password", "Wrong-Pass-2026"))
                .post("/auth/login").then().statusCode(401)
                .body("message", equalTo("Nom d\u2019utilisateur, e-mail ou mot de passe incorrect."));
    }

    private Response requestReset(String email) {
        return Api.guest().body(Map.of("email", email)).post("/auth/password-reset/code");
    }
}
