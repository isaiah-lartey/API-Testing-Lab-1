package com.kakum.apitests;

import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.kakum.apitests.support.ApiTest;
import com.kakum.apitests.support.TestData;
import io.qameta.allure.Feature;
import io.restassured.response.ValidatableResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Feature("Availability")
class AvailabilityTest extends ApiTest {

    private static final String AVAILABILITY_SCHEMA = "schemas/availability.json";
    private static final String ERROR_SCHEMA = "schemas/api-error.json";
    private static final int STAY_NIGHTS = 4;

    private static ValidatableResponse check(Object cabinId, LocalDate from, LocalDate to) {
        return given().spec(SPEC).queryParam("from", from.toString()).queryParam("to", to.toString())
            .when().get("/api/cabins/{id}/availability", cabinId)
            .then();
    }

    private static void reserve(UUID id, long cabinId, LocalDate checkIn, int nights) {
        given().spec(SPEC).body(TestData.reservation(cabinId, checkIn, checkIn.plusDays(nights), 2))
        .when().put("/api/reservations/{id}", id)
        .then().statusCode(201);
    }

    @Test
    void freeWindowIsAvailableAndPriced() {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var from = TestData.checkIn();

        var json = check(cabin.id(), from, from.plusDays(3))
                .statusCode(200)
                .body(matchesJsonSchemaInClasspath(AVAILABILITY_SCHEMA))
                .body("available", equalTo(true))
                .body("occupied.size()", equalTo(0))
                .extract().jsonPath();

        var expected = new BigDecimal(TestData.NIGHTLY_RATE).multiply(BigDecimal.valueOf(3));
        assertEquals(0, expected.compareTo(new BigDecimal(json.getString("totalPrice"))),
                "total price is nights x nightly rate");
    }

    @Test
    void takenWindowIsUnavailableWithNoPriceAndShowsTheStay() {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var from = TestData.checkIn();
        reserve(UUID.randomUUID(), cabin.id(), from, STAY_NIGHTS);

        check(cabin.id(), from.plusDays(2), from.plusDays(6))
                .statusCode(200)
                .body(matchesJsonSchemaInClasspath(AVAILABILITY_SCHEMA))
                .body("available", equalTo(false))
                .body("totalPrice", nullValue())
                .body("occupied.checkIn", hasItem(from.toString()))
                .body("occupied.checkOut", hasItem(from.plusDays(STAY_NIGHTS).toString()));
    }

    @Test
    void cancelledStayNoLongerBlocksTheDates() {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var from = TestData.checkIn();
        var id = UUID.randomUUID();
        reserve(id, cabin.id(), from, STAY_NIGHTS);
        given().spec(SPEC).when().delete("/api/reservations/{id}", id).then().statusCode(204);

        check(cabin.id(), from, from.plusDays(STAY_NIGHTS))
                .statusCode(200)
                .body("available", equalTo(true))
                .body("occupied.size()", equalTo(0));
    }

    @Test
    void sameDayTurnoverIsAvailableOnBothSides() {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var from = TestData.checkIn();
        reserve(UUID.randomUUID(), cabin.id(), from, STAY_NIGHTS);

        check(cabin.id(), from.plusDays(STAY_NIGHTS), from.plusDays(STAY_NIGHTS + 3))
                .statusCode(200)
                .body("available", equalTo(true))
                .body("occupied.checkIn", not(hasItem(from.toString())));

        check(cabin.id(), from.minusDays(3), from)
                .statusCode(200)
                .body("available", equalTo(true));
    }

    @Test
    void laterStaysAreListedEvenWhenTheWindowIsFree() {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var from = TestData.checkIn();
        reserve(UUID.randomUUID(), cabin.id(), from.plusDays(10), STAY_NIGHTS);

        check(cabin.id(), from, from.plusDays(3))
                .statusCode(200)
                .body("available", equalTo(true))
                .body("occupied.checkIn", hasItem(from.plusDays(10).toString()));
    }

    @Test
    void frontDeskBookingShowsAsOccupied() {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var from = TestData.checkIn();
        given().spec(SPEC).body(TestData.reservation(cabin.id(), from, from.plusDays(STAY_NIGHTS), 2))
        .when().post("/api/bookings")
        .then().statusCode(201);

        check(cabin.id(), from, from.plusDays(STAY_NIGHTS))
                .statusCode(200)
                .body("available", equalTo(false))
                .body("occupied.checkIn", hasItem(from.toString()));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "from equals to,  30, 30",
            "to before from,  30, 29"
    })
    void invalidRangeIs400(String scenario, int fromDays, int toDays) {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var today = LocalDate.now();

        check(cabin.id(), today.plusDays(fromDays), today.plusDays(toDays))
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));
    }

    @ParameterizedTest(name = "missing {0}")
    @CsvSource({"from", "to"})
    void missingQueryParameterIs400(String missing) {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var request = given().spec(SPEC);
        if (!missing.equals("from")) {
            request = request.queryParam("from", TestData.checkIn().toString());
        }
        if (!missing.equals("to")) {
            request = request.queryParam("to", TestData.checkIn().plusDays(2).toString());
        }

        request.when().get("/api/cabins/{id}/availability", cabin.id())
                .then().statusCode(400).body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));
    }

    @Test
    void wrongDateFormatIs400() {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);

        given().spec(SPEC).queryParam("from", "22-01-2027").queryParam("to", "25-01-2027")
        .when().get("/api/cabins/{id}/availability", cabin.id())
        .then().statusCode(400).body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));
    }

    @Test
    void unknownCabinIs404() {
        var from = TestData.checkIn();

        check(TestData.UNKNOWN_ID, from, from.plusDays(2))
                .statusCode(404)
                .body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));
    }

    @Test
    void cabinIdThatIsNotANumberIs400() {
        var from = TestData.checkIn();

        check("abc", from, from.plusDays(2))
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));
    }
}