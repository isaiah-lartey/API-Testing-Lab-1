package com.kakum.apitests;

import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

import io.qameta.allure.Feature;
import com.kakum.apitests.support.ApiTest;
import com.kakum.apitests.support.TestData;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Feature("Validation")
class ReservationValidationTest extends ApiTest {

    private static final String RATE = "500.00";
    private static final String ERROR_SCHEMA = "schemas/api-error.json";

    private static Map<String, Object> validBody(long cabinId) {
        var checkIn = TestData.checkIn();
        var body = new LinkedHashMap<String, Object>();
        body.put("cabinId", cabinId);
        body.put("checkIn", checkIn.toString());
        body.put("checkOut", checkIn.plusDays(3).toString());
        body.put("guests", 2);
        body.put("guestName", "Test Guest");
        body.put("phone", "0240000000");
        return body;
    }

    private static String json(Map<String, Object> body) {
        return body.entrySet().stream()
                .map(e -> "\"" + e.getKey() + "\":"
                        + (e.getValue() instanceof String s ? "\"" + s + "\"" : e.getValue()))
                .collect(Collectors.joining(",", "{", "}"));
    }

    private static void assertNothingStored(long cabinId) {
        given().spec(SPEC).queryParam("cabinId", cabinId)
        .when().get("/api/reservations")
        .then().statusCode(200).body("size()", equalTo(0));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "missing cabinId,    cabinId,   missing",
            "missing checkIn,    checkIn,   missing",
            "missing checkOut,   checkOut,  missing",
            "missing guestName,  guestName, missing",
            "blank guestName,    guestName, blank",
            "missing phone,      phone,     missing",
            "blank phone,        phone,     blank",
            "zero guests,        guests,    zero",
            "negative guests,    guests,    negative"
    })
    void invalidFieldIsRefusedAndNamed(String scenario, String field, String mode) {
        var cabin = TestData.newCabin(2, RATE);
        var body = validBody(cabin.id());
        switch (mode) {
            case "missing" -> body.remove(field);
            case "blank" -> body.put(field, "");
            case "zero" -> body.put(field, 0);
            case "negative" -> body.put(field, -1);
            default -> throw new IllegalArgumentException(mode);
        }

        given().spec(SPEC).body(json(body))
        .when().put("/api/reservations/{id}", UUID.randomUUID())
        .then().statusCode(400)
                .body(matchesJsonSchemaInClasspath(ERROR_SCHEMA))
                .body("fields." + field, notNullValue());

        assertNothingStored(cabin.id());
    }

    @Test
    void guestsAboveCapacityAreRefusedAndAtCapacityAreAccepted() {
        var cabin = TestData.newCabin(2, RATE);
        var checkIn = TestData.checkIn();

        given().spec(SPEC).body(TestData.reservation(cabin.id(), checkIn, checkIn.plusDays(2), 3))
        .when().put("/api/reservations/{id}", UUID.randomUUID())
        .then().statusCode(400).body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));
        assertNothingStored(cabin.id());

        given().spec(SPEC).body(TestData.reservation(cabin.id(), checkIn, checkIn.plusDays(2), 2))
        .when().put("/api/reservations/{id}", UUID.randomUUID())
        .then().statusCode(201);
    }

    @Test
    void missingGuestsIs400() {
        var cabin = TestData.newCabin(2, RATE);
        var body = validBody(cabin.id());
        body.remove("guests");

        // guests is a primitive int in the API, so a missing value is rejected as unreadable JSON, with no field name.
        given().spec(SPEC).body(json(body))
        .when().put("/api/reservations/{id}", UUID.randomUUID())
        .then().statusCode(400).body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));

        assertNothingStored(cabin.id());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "check-out equals check-in,   30, 30",
            "check-out before check-in,   30, 29",
            "check-in in the past,        -1,  2",
            "stay of 366 nights,          30, 396"
    })
    void invalidDatesAreRefused(String scenario, int inDays, int outDays) {
        var cabin = TestData.newCabin(2, RATE);
        var today = LocalDate.now();

        given().spec(SPEC)
                .body(TestData.reservation(cabin.id(), today.plusDays(inDays), today.plusDays(outDays), 2))
        .when().put("/api/reservations/{id}", UUID.randomUUID())
        .then().statusCode(400).body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));

        assertNothingStored(cabin.id());
    }

    @Test
    void longestAllowedStayOf365NightsIsAccepted() {
        var cabin = TestData.newCabin(2, RATE);
        var checkIn = TestData.checkIn();

        given().spec(SPEC).body(TestData.reservation(cabin.id(), checkIn, checkIn.plusDays(365), 2))
        .when().put("/api/reservations/{id}", UUID.randomUUID())
        .then().statusCode(201).body("nights", equalTo(365));
    }

    @Test
    void unknownCabinIs404() {
        var cabin = TestData.newCabin(2, RATE);
        var checkIn = TestData.checkIn();
        long unknownCabin = cabin.id() + 1_000_000;

        given().spec(SPEC).body(TestData.reservation(unknownCabin, checkIn, checkIn.plusDays(2), 2))
        .when().put("/api/reservations/{id}", UUID.randomUUID())
        .then().statusCode(404).body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));
    }

    @Test
    void brokenJsonIs400() {
        given().spec(SPEC).body("{\"cabinId\":")
        .when().put("/api/reservations/{id}", UUID.randomUUID())
        .then().statusCode(400).body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));
    }

    @Test
    void wrongDateFormatIs400() {
        var cabin = TestData.newCabin(2, RATE);
        var body = validBody(cabin.id());
        body.put("checkIn", "22-01-2027");

        given().spec(SPEC).body(json(body))
        .when().put("/api/reservations/{id}", UUID.randomUUID())
        .then().statusCode(400).body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));
    }

    @Test
    void missingBodyIs400() {
        given().spec(SPEC)
        .when().put("/api/reservations/{id}", UUID.randomUUID())
        .then().statusCode(400).body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));
    }

    @Test
    void putWithAnIdThatIsNotAUuidIs400() {
        var cabin = TestData.newCabin(2, RATE);
        var checkIn = TestData.checkIn();

        given().spec(SPEC).body(TestData.reservation(cabin.id(), checkIn, checkIn.plusDays(2), 2))
        .when().put("/api/reservations/not-a-uuid")
        .then().statusCode(400).body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            "GET,    /api/reservations/not-a-uuid",
            "DELETE, /api/reservations/not-a-uuid",
            "GET,    /api/reservations/not-a-uuid/history",
            "GET,    /api/reservations?cabinId=abc"
    })
    void unreadableParameterIs400(String method, String uri) {
        given().spec(SPEC)
        .when().request(method, uri)
        .then().statusCode(400).body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));
    }
}