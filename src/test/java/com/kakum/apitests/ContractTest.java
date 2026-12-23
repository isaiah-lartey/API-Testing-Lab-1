package com.kakum.apitests;

import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;

import io.qameta.allure.Feature;
import com.kakum.apitests.support.ApiTest;
import com.kakum.apitests.support.TestData;
import java.util.UUID;
import org.junit.jupiter.api.Test;

@Feature("Contract")
class ContractTest extends ApiTest {

    @Test
    void createdReservationMatchesTheReservationSchema() {
        var cabin = TestData.newCabin(2, "500.00");
        var checkIn = TestData.checkIn();

        given().spec(SPEC)
                .body(TestData.reservation(cabin.id(), checkIn, checkIn.plusDays(2), 2))
        .when().put("/api/reservations/{id}", UUID.randomUUID())
        .then().statusCode(201)
                .body(matchesJsonSchemaInClasspath("schemas/reservation.json"));
    }

    @Test
    void notFoundMatchesTheErrorSchema() {
        given().spec(SPEC)
        .when().get("/api/reservations/{id}", UUID.randomUUID())
        .then().statusCode(404)
                .body(matchesJsonSchemaInClasspath("schemas/api-error.json"));
    }

    @Test
    void invalidInputMatchesTheErrorSchemaAndNamesTheField() {
        var cabin = TestData.newCabin(2, "500.00");
        var checkIn = TestData.checkIn();
        var body = TestData.reservation(cabin.id(), checkIn, checkIn.plusDays(2), 0);

        given().spec(SPEC).body(body)
        .when().put("/api/reservations/{id}", UUID.randomUUID())
        .then().statusCode(400)
                .body(matchesJsonSchemaInClasspath("schemas/api-error.json"))
                .body("fields.guests", org.hamcrest.Matchers.notNullValue());
    }
}