package com.kakum.apitests;

import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.kakum.apitests.support.ApiTest;
import com.kakum.apitests.support.TestData;
import io.qameta.allure.Feature;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Feature("Read and cancel")
class ReservationReadCancelTest extends ApiTest {

    private static final BigDecimal RATE = new BigDecimal(TestData.NIGHTLY_RATE);
    private static final int NIGHTS = 3;

    private record Booked(UUID id, TestData.Cabin cabin, LocalDate checkIn, Map<String, Object> body) {}

    private static Booked book() {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var id = UUID.randomUUID();
        var checkIn = TestData.checkIn();
        var body = TestData.reservation(cabin.id(), checkIn, checkIn.plusDays(NIGHTS), 2);
        given().spec(SPEC).body(body)
        .when().put("/api/reservations/{id}", id)
        .then().statusCode(201);
        return new Booked(id, cabin, checkIn, body);
    }

    private static void cancel(UUID id) {
        given().spec(SPEC).when().delete("/api/reservations/{id}", id).then().statusCode(204);
    }

    @Test
    void readsBackWhatWasBooked() {
        var booked = book();

        var json = given().spec(SPEC)
                .when().get("/api/reservations/{id}", booked.id())
                .then().statusCode(200)
                        .body(matchesJsonSchemaInClasspath("schemas/reservation.json"))
                        .body("id", equalTo(booked.id().toString()))
                        .body("cabinId", equalTo((int) booked.cabin().id()))
                        .body("checkIn", equalTo(booked.checkIn().toString()))
                        .body("nights", equalTo(NIGHTS))
                        .body("status", equalTo("CONFIRMED"))
                        .extract().jsonPath();

        var expectedTotal = RATE.multiply(BigDecimal.valueOf(NIGHTS));
        assertEquals(0, expectedTotal.compareTo(new BigDecimal(json.getString("totalPrice"))),
                "total price is nights x nightly rate");
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            "GET,    /api/reservations/%s",
            "DELETE, /api/reservations/%s",
            "GET,    /api/reservations/%s/history"
    })
    void unknownReservationIs404(String method, String template) {
        given().spec(SPEC)
        .when().request(method, template.formatted(UUID.randomUUID()))
        .then().statusCode(404).body(matchesJsonSchemaInClasspath("schemas/api-error.json"));
    }

    @Test
    void cancelKeepsTheRecordAndLogsIt() {
        var booked = book();

        cancel(booked.id());

        given().spec(SPEC)
        .when().get("/api/reservations/{id}", booked.id())
        .then().statusCode(200).body("status", equalTo("CANCELLED"));

        given().spec(SPEC)
        .when().get("/api/reservations/{id}/history", booked.id())
        .then().statusCode(200).body("type", contains("CREATED", "CANCELLED"));
    }

    @Test
    void cancellingTwiceIsHarmlessAndLogsOnce() {
        var booked = book();

        cancel(booked.id());
        cancel(booked.id());

        given().spec(SPEC)
        .when().get("/api/reservations/{id}/history", booked.id())
        .then().body("type", contains("CREATED", "CANCELLED"));

        given().spec(SPEC).queryParam("cabinId", booked.cabin().id())
        .when().get("/api/reservations")
        .then().body("size()", equalTo(1));
    }

    @Test
    void retryAfterCancellationDoesNotRevive() {
        var booked = book();
        cancel(booked.id());

        given().spec(SPEC).body(booked.body())
        .when().put("/api/reservations/{id}", booked.id())
        .then().statusCode(200).body("status", equalTo("CANCELLED"));

        given().spec(SPEC)
        .when().get("/api/reservations/{id}/history", booked.id())
        .then().body("type", contains("CREATED", "CANCELLED"));
    }

    @Test
    void cabinFilterReturnsOnlyThatCabinsReservations() {
        var first = book();
        var other = book();

        given().spec(SPEC).queryParam("cabinId", first.cabin().id())
        .when().get("/api/reservations")
        .then().statusCode(200)
                .body("id", contains(first.id().toString()))
                .body("cabinId", everyItem(equalTo((int) first.cabin().id())));
    }

    @Test
    void unfilteredListIncludesTheReservation() {
        var booked = book();

        given().spec(SPEC)
        .when().get("/api/reservations")
        .then().statusCode(200).body("id", hasItem(booked.id().toString()));
    }

    @Test
    void filterOnACabinWithNoReservationsReturnsAnEmptyList() {
        given().spec(SPEC).queryParam("cabinId", TestData.UNKNOWN_ID)
        .when().get("/api/reservations")
        .then().statusCode(200).body("size()", equalTo(0));
    }
}