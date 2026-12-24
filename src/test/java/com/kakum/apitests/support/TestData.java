package com.kakum.apitests.support;

import static io.restassured.RestAssured.given;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Builds unique data per test so tests are independent and repeatable on a running API. */
public final class TestData {

    public static final String NIGHTLY_RATE = "500.00";
    /** An id no cabin or booking will reach during a test run. */
    public static final long UNKNOWN_ID = 999_999_999L;

    public record Cabin(long id, int sleeps) {}

    private TestData() {}

    /** Creates a cabin only this test uses, so no other test can occupy its dates. */
    public static Cabin newCabin(int sleeps, String nightlyRate) {
        long id = given().spec(ApiTest.SPEC).body(cabin(sleeps, nightlyRate))
                .when().post("/api/cabins")
                .then().statusCode(201)
                .extract().jsonPath().getLong("id");
        return new Cabin(id, sleeps);
    }

    /** A valid cabin request body. The map is mutable so a test can break one field. */
    public static Map<String, Object> cabin(int sleeps, String nightlyRate) {
        var body = new LinkedHashMap<String, Object>();
        body.put("name", "Test cabin " + UUID.randomUUID());
        body.put("sleeps", sleeps);
        body.put("nightlyRate", new BigDecimal(nightlyRate));
        return body;
    }

    public static LocalDate checkIn() {
        return LocalDate.now().plusDays(ThreadLocalRandom.current().nextInt(30, 300));
    }

    /** A valid reservation or booking body. The map is mutable so a test can break one field. */
    public static Map<String, Object> reservation(long cabinId, LocalDate checkIn, LocalDate checkOut, int guests) {
        var body = new LinkedHashMap<String, Object>();
        body.put("cabinId", cabinId);
        body.put("checkIn", checkIn.toString());
        body.put("checkOut", checkOut.toString());
        body.put("guests", guests);
        body.put("guestName", "Test Guest");
        body.put("phone", "0240000000");
        return body;
    }
}