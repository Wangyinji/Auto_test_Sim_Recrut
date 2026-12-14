package fr.isep.coursetests.support;

import java.util.UUID;

/** A new identity for one test, so tests never depend on each other. */
public record Account(String username, String email, String password) {
    public static Account fresh() {
        String name = "qa_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return new Account(name, name + "@example.test", "First-Pass-2026");
    }

    public Account withPassword(String value) { return new Account(username, email, value); }
}
