package com.kakum.apitests;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.kakum.apitests.support.ApiTest;
import com.kakum.apitests.support.Concurrency;
import com.kakum.apitests.support.TestData;
import io.qameta.allure.Feature;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

@Feature("Retry safety")
class ReservationRetryTest extends ApiTest {

    @Test
    void repeatedRequestCreatesNoDuplicate() {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var id = UUID.randomUUID();
        var checkIn = TestData.checkIn();
        var body = TestData.reservation(cabin.id(), checkIn, checkIn.plusDays(3), 2);

        given().spec(SPEC).body(body)
        .when().put("/api/reservations/{id}", id)
        .then().statusCode(201);

        given().spec(SPEC).body(body)
        .when().put("/api/reservations/{id}", id)
        .then().statusCode(200)
                .body("id", equalTo(id.toString()));

        // State after the retry: one reservation, one history event.
        given().spec(SPEC).queryParam("cabinId", cabin.id())
        .when().get("/api/reservations")
        .then().statusCode(200)
                .body("size()", equalTo(1))
                .body("id", contains(id.toString()));

        given().spec(SPEC)
        .when().get("/api/reservations/{id}/history", id)
        .then().statusCode(200)
                .body("type", contains("CREATED"));
    }

    @Test
    void sameIdWithDifferentDetailsIsRefusedAndOriginalIsKept() {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var id = UUID.randomUUID();
        var checkIn = TestData.checkIn();
        var original = TestData.reservation(cabin.id(), checkIn, checkIn.plusDays(3), 2);
        var changed = TestData.reservation(cabin.id(), checkIn.plusDays(10), checkIn.plusDays(12), 1);

        given().spec(SPEC).body(original)
        .when().put("/api/reservations/{id}", id)
        .then().statusCode(201);

        given().spec(SPEC).body(changed)
        .when().put("/api/reservations/{id}", id)
        .then().statusCode(409);

        given().spec(SPEC)
        .when().get("/api/reservations/{id}", id)
        .then().statusCode(200)
                .body("checkIn", equalTo(checkIn.toString()))
                .body("guests", equalTo(2));
    }

    @Test
    void parallelIdenticalRequestsCreateExactlyOneReservation() throws Exception {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var id = UUID.randomUUID();
        var checkIn = TestData.checkIn();
        var body = TestData.reservation(cabin.id(), checkIn, checkIn.plusDays(3), 2);

        int clients = 8;
        List<Integer> codes = Concurrency.runTogether(clients,
                i -> given().spec(SPEC).body(body)
                        .when().put("/api/reservations/{id}", id)
                        .then().extract().statusCode());

        assertEquals(1, Collections.frequency(codes, 201), "exactly one create");
        assertEquals(clients - 1, Collections.frequency(codes, 200), "the rest are repeats");

        given().spec(SPEC).queryParam("cabinId", cabin.id())
        .when().get("/api/reservations")
        .then().body("size()", equalTo(1));
    }
}