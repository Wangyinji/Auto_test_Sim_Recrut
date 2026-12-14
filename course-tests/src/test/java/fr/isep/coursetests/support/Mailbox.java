package fr.isep.coursetests.support;

import static io.restassured.RestAssured.given;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the codes that the application sends to the local Mailpit inbox. */
public final class Mailbox {
    private static final Pattern CODE = Pattern.compile("\\b(\\d{6})\\b");

    private Mailbox() { }

    public static String latestCode(String address) { return codeAfter(address, 0); }

    /** Ignores the emails that were already there: pass the count taken before the request. */
    public static String codeAfter(String address, int earlier) {
        return Wait.until("an email for " + address, () -> {
            if (count(address) <= earlier) return null;
            String id = given().queryParam("query", "to:\"" + address + "\"").get(Settings.MAIL + "/search")
                    .then().statusCode(200).extract().path("messages[0].ID");
            if (id == null) return null;
            String text = given().get(Settings.MAIL + "/message/" + id).then().statusCode(200).extract().path("Text");
            Matcher matcher = CODE.matcher(text);
            return matcher.find() ? matcher.group(1) : null;
        });
    }

    public static int count(String address) {
        return given().queryParam("query", "to:\"" + address + "\"").get(Settings.MAIL + "/search")
                .then().statusCode(200).extract().path("messages_count");
    }
}
