package com.kakum.apitests;

import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.qameta.allure.Feature;
import com.kakum.apitests.support.ApiTest;
import com.kakum.apitests.support.TestData;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Feature("Overlap refusal")
class ReservationOverlapTest extends ApiTest {

    private static final int EXISTING_NIGHTS = 4;

    private static int put(UUID id, String body) {
        return given().spec(SPEC).body(body)
                .when().put("/api/reservations/{id}", id)
                .then().extract().statusCode();
    }

    private static String stay(long cabinId, LocalDate checkIn, int fromDay, int toDay) {
        return TestData.reservation(cabinId, checkIn.plusDays(fromDay), checkIn.plusDays(toDay), 2);
    }

    @Test
    void overlappingRequestWithNewIdIsRefusedAndStoresNothing() {
        var cabin = TestData.newCabin(2, "500.00");
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        var checkIn = TestData.checkIn();

        assertEquals(201, put(first, stay(cabin.id(), checkIn, 0, EXISTING_NIGHTS)));

        given().spec(SPEC).body(stay(cabin.id(), checkIn, 2, 6))
        .when().put("/api/reservations/{id}", second)
        .then().statusCode(409)
                .body(matchesJsonSchemaInClasspath("schemas/api-error.json"));

        // State after the refusal: the second id was never stored; the first is untouched.
        given().spec(SPEC)
        .when().get("/api/reservations/{id}", second)
        .then().statusCode(404);

        given().spec(SPEC).queryParam("cabinId", cabin.id())
        .when().get("/api/reservations")
        .then().body("size()", equalTo(1));

        given().spec(SPEC)
        .when().get("/api/reservations/{id}", first)
        .then().statusCode(200)
                .body("status", equalTo("CONFIRMED"));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "same range,        0, 4",
            "starts inside,     2, 6",
            "ends inside,      -2, 2",
            "contained,         1, 3",
            "contains,         -1, 5",
            "last night only,   3, 5",
            "first night only, -1, 1"
    })
    void everyKindOfOverlapIsRefused(String shape, int fromDay, int toDay) {
        var cabin = TestData.newCabin(2, "500.00");
        var checkIn = TestData.checkIn();

        assertEquals(201, put(UUID.randomUUID(), stay(cabin.id(), checkIn, 0, EXISTING_NIGHTS)));

        assertEquals(409, put(UUID.randomUUID(), stay(cabin.id(), checkIn, fromDay, toDay)), shape);
    }

    @Test
    void sameDayTurnoverIsAllowedOnBothSides() {
        var cabin = TestData.newCabin(2, "500.00");
        var checkIn = TestData.checkIn();

        assertEquals(201, put(UUID.randomUUID(), stay(cabin.id(), checkIn, 0, EXISTING_NIGHTS)));

        assertEquals(201, put(UUID.randomUUID(), stay(cabin.id(), checkIn, -3, 0)), "ends on check-in day");
        assertEquals(201, put(UUID.randomUUID(), stay(cabin.id(), checkIn, EXISTING_NIGHTS, 7)), "starts on check-out day");
    }

    @Test
    void cancelledStayFreesItsDates() {
        var cabin = TestData.newCabin(2, "500.00");
        var first = UUID.randomUUID();
        var checkIn = TestData.checkIn();
        var body = stay(cabin.id(), checkIn, 0, EXISTING_NIGHTS);

        assertEquals(201, put(first, body));
        given().spec(SPEC).when().delete("/api/reservations/{id}", first).then().statusCode(204);

        assertEquals(201, put(UUID.randomUUID(), body));
    }

    @Test
    void parallelOverlappingRequestsLetExactlyOneThrough() throws Exception {
        var cabin = TestData.newCabin(2, "500.00");
        var checkIn = TestData.checkIn();
        var body = stay(cabin.id(), checkIn, 0, EXISTING_NIGHTS);

        int clients = 8;
        var pool = Executors.newFixedThreadPool(clients);
        var go = new CountDownLatch(1);
        List<Future<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < clients; i++) {
            var id = UUID.randomUUID();
            calls.add(pool.submit(() -> {
                go.await();
                return put(id, body);
            }));
        }
        go.countDown();
        List<Integer> codes = new ArrayList<>();
        for (var call : calls) {
            codes.add(call.get());
        }
        pool.shutdown();

        assertEquals(1, Collections.frequency(codes, 201), "exactly one booking wins");
        assertEquals(clients - 1, Collections.frequency(codes, 409), "the rest are refused");

        given().spec(SPEC).queryParam("cabinId", cabin.id())
        .when().get("/api/reservations")
        .then().body("size()", equalTo(1));
    }
}