package com.kakum.apitests;

import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.kakum.apitests.support.ApiTest;
import com.kakum.apitests.support.Concurrency;
import com.kakum.apitests.support.TestData;
import io.qameta.allure.Feature;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Feature("Overlap refusal")
class ReservationOverlapTest extends ApiTest {

    private static final int EXISTING_NIGHTS = 4;

    private static int putStatus(UUID id, Map<String, Object> body) {
        return given().spec(SPEC).body(body)
                .when().put("/api/reservations/{id}", id)
                .then().extract().statusCode();
    }

    /** Unlike comparing the returned code, this logs the exchange when the status is wrong. */
    private static void putExpecting(int status, UUID id, Map<String, Object> body) {
        given().spec(SPEC).body(body)
        .when().put("/api/reservations/{id}", id)
        .then().statusCode(status);
    }

    private static Map<String, Object> stay(long cabinId, LocalDate checkIn, int fromDay, int toDay) {
        return TestData.reservation(cabinId, checkIn.plusDays(fromDay), checkIn.plusDays(toDay), 2);
    }

    @Test
    void overlappingRequestWithNewIdIsRefusedAndStoresNothing() {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        var checkIn = TestData.checkIn();

        putExpecting(201, first, stay(cabin.id(), checkIn, 0, EXISTING_NIGHTS));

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
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var checkIn = TestData.checkIn();

        putExpecting(201, UUID.randomUUID(), stay(cabin.id(), checkIn, 0, EXISTING_NIGHTS));

        var refusedId = UUID.randomUUID();
        putExpecting(409, refusedId, stay(cabin.id(), checkIn, fromDay, toDay));

        // The refused request stored nothing: no record under the refused id, only the original stay exists.
        given().spec(SPEC)
        .when().get("/api/reservations/{id}", refusedId)
        .then().statusCode(404);

        given().spec(SPEC).queryParam("cabinId", cabin.id())
        .when().get("/api/reservations")
        .then().body("size()", equalTo(1));
    }

    @Test
    void sameDayTurnoverIsAllowedOnBothSides() {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var checkIn = TestData.checkIn();

        putExpecting(201, UUID.randomUUID(), stay(cabin.id(), checkIn, 0, EXISTING_NIGHTS));

        putExpecting(201, UUID.randomUUID(), stay(cabin.id(), checkIn, -3, 0));
        putExpecting(201, UUID.randomUUID(), stay(cabin.id(), checkIn, EXISTING_NIGHTS, 7));
    }

    @Test
    void cancelledStayFreesItsDates() {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var first = UUID.randomUUID();
        var checkIn = TestData.checkIn();
        var body = stay(cabin.id(), checkIn, 0, EXISTING_NIGHTS);

        putExpecting(201, first, body);
        given().spec(SPEC).when().delete("/api/reservations/{id}", first).then().statusCode(204);

        putExpecting(201, UUID.randomUUID(), body);
    }

    @Test
    void parallelOverlappingRequestsLetExactlyOneThrough() throws Exception {
        var cabin = TestData.newCabin(2, TestData.NIGHTLY_RATE);
        var checkIn = TestData.checkIn();
        var body = stay(cabin.id(), checkIn, 0, EXISTING_NIGHTS);

        int clients = 8;
        List<Integer> codes = Concurrency.runTogether(clients,
                i -> putStatus(UUID.randomUUID(), body));

        assertEquals(1, Collections.frequency(codes, 201), "exactly one booking wins");
        assertEquals(clients - 1, Collections.frequency(codes, 409), "the rest are refused");

        given().spec(SPEC).queryParam("cabinId", cabin.id())
        .when().get("/api/reservations")
        .then().body("size()", equalTo(1));
    }
}