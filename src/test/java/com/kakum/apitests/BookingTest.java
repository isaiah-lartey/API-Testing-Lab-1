package com.kakum.apitests;

import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;

import io.qameta.allure.Feature;
import com.kakum.apitests.support.ApiTest;
import com.kakum.apitests.support.TestData;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Feature("Bookings")
class BookingTest extends ApiTest {

    private static final String ERROR_SCHEMA = "schemas/api-error.json";
    private static final long UNKNOWN_ID = 999_999_999L;

    private static Map<String, Object> validBody() {
        var checkIn = TestData.checkIn();
        var body = new LinkedHashMap<String, Object>();
        body.put("cabinId", TestData.newCabin(2, "500.00").id());
        body.put("checkIn", checkIn.toString());
        body.put("checkOut", checkIn.plusDays(3).toString());
        body.put("guests", 2);
        body.put("guestName", "Test Guest");
        body.put("phone", "0240000000");
        return body;
    }

    private static int create(Map<String, Object> body) {
        return given().spec(SPEC).body(body)
                .when().post("/api/bookings")
                .then().statusCode(201)
                .extract().path("id");
    }

    @Test
    void createReturns201WithLocation() {
        var response = given().spec(SPEC).body(validBody())
                .when().post("/api/bookings")
                .then().statusCode(201)
                        .body(matchesJsonSchemaInClasspath("schemas/booking.json"))
                        .extract().response();

        int id = response.path("id");
        response.then().header("Location", endsWith("/api/bookings/" + id));
    }

    @Test
    void createdBookingCanBeReadAloneAndInLists() {
        var body = validBody();
        int id = create(body);

        given().spec(SPEC)
        .when().get("/api/bookings/{id}", id)
        .then().statusCode(200).body("id", equalTo(id));

        given().spec(SPEC)
        .when().get("/api/bookings")
        .then().statusCode(200).body("id", hasItem(id));

        given().spec(SPEC).queryParam("cabinId", body.get("cabinId"))
        .when().get("/api/bookings")
        .then().statusCode(200).body("id", hasItem(id));
    }

    @Test
    void updateChangesTheStoredBooking() {
        var body = validBody();
        int id = create(body);
        body.put("guestName", "Changed Guest");

        given().spec(SPEC).body(body)
        .when().put("/api/bookings/{id}", id)
        .then().statusCode(200);

        given().spec(SPEC)
        .when().get("/api/bookings/{id}", id)
        .then().body("guestName", equalTo("Changed Guest"));
    }

    @Test
    void deleteRemovesTheBooking() {
        int id = create(validBody());

        given().spec(SPEC)
        .when().delete("/api/bookings/{id}", id)
        .then().statusCode(204);

        given().spec(SPEC)
        .when().get("/api/bookings/{id}", id)
        .then().statusCode(404);
    }

    @ParameterizedTest(name = "{1} {0}")
    @CsvSource({
            "cabinId,   missing",
            "checkIn,   missing",
            "checkOut,  missing",
            "guests,    zero",
            "guestName, blank",
            "phone,     missing"
    })
    void invalidFieldIsRefusedAndNamedOnCreateAndUpdate(String field, String mode) {
        var body = validBody();
        int id = create(body);
        switch (mode) {
            case "missing" -> body.remove(field);
            case "blank" -> body.put(field, "");
            case "zero" -> body.put(field, 0);
            default -> throw new IllegalArgumentException(mode);
        }

        given().spec(SPEC).body(body)
        .when().post("/api/bookings")
        .then().statusCode(400)
                .body(matchesJsonSchemaInClasspath(ERROR_SCHEMA))
                .body("fields." + field, notNullValue());

        given().spec(SPEC).body(body)
        .when().put("/api/bookings/{id}", id)
        .then().statusCode(400)
                .body("fields." + field, notNullValue());
    }

    @Test
    void checkOutNotAfterCheckInIs400() {
        var body = validBody();
        body.put("checkOut", body.get("checkIn"));

        given().spec(SPEC).body(body)
        .when().post("/api/bookings")
        .then().statusCode(400).body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));
    }

    @ParameterizedTest
    @CsvSource({"GET", "PUT", "DELETE"})
    void unknownBookingIs404(String method) {
        var request = given().spec(SPEC);
        if (method.equals("PUT")) {
            request.body(validBody());
        }

        request.when().request(method, "/api/bookings/{id}", UNKNOWN_ID)
                .then().statusCode(404).body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));
    }

    @Test
    void unknownCabinIs404() {
        var body = validBody();
        body.put("cabinId", UNKNOWN_ID);

        given().spec(SPEC).body(body)
        .when().post("/api/bookings")
        .then().statusCode(404).body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));
    }
}