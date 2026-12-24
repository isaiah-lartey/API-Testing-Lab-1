package com.kakum.apitests;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThan;

import com.kakum.apitests.support.ApiTest;
import com.kakum.apitests.support.TestData;
import io.qameta.allure.Feature;
import java.util.UUID;
import org.junit.jupiter.api.Test;

@Feature("Smoke")
class SmokeTest extends ApiTest {

    @Test
    void listsCabinsAsJson() {
        given().spec(SPEC)
        .when().get("/api/cabins")
        .then().statusCode(200)
                .contentType("application/json")
                .body("size()", greaterThan(0));
    }

    @Test
    void unknownReservationIs404() {
        given().spec(SPEC)
        .when().get("/api/reservations/{id}", UUID.randomUUID())
        .then().statusCode(404)
                .contentType("application/json")
                .body("status", equalTo(404));
    }

    @Test
    void reservingAFreeCabinReturns201WithLocation() {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var id = UUID.randomUUID();
        var checkIn = TestData.checkIn();

        given().spec(SPEC)
                .body(TestData.reservation(cabin.id(), checkIn, checkIn.plusDays(3), 2))
        .when().put("/api/reservations/{id}", id)
        .then().statusCode(201)
                .header("Location", endsWith("/api/reservations/" + id))
                .body("id", equalTo(id.toString()))
                .body("status", equalTo("CONFIRMED"));
    }
}