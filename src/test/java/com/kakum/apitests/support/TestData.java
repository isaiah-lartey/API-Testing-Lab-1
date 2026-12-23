package com.kakum.apitests.support;

import static io.restassured.RestAssured.given;

import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Builds unique data per test so tests are independent and repeatable on a running API. */
public final class TestData {

    public record Cabin(long id, int sleeps) {}

    private TestData() {}

    /** Creates a cabin only this test uses, so no other test can occupy its dates. */
    public static Cabin newCabin(int sleeps, String nightlyRate) {
        var body = """
                {"name":"Test cabin %s","sleeps":%d,"nightlyRate":%s}
                """.formatted(UUID.randomUUID(), sleeps, nightlyRate);
        long id = given().spec(ApiTest.SPEC).body(body)
                .when().post("/api/cabins")
                .then().statusCode(201)
                .extract().jsonPath().getLong("id");
        return new Cabin(id, sleeps);
    }

    public static LocalDate checkIn() {
        return LocalDate.now().plusDays(ThreadLocalRandom.current().nextInt(30, 300));
    }

    public static String reservation(long cabinId, LocalDate checkIn, LocalDate checkOut, int guests) {
        return """
                {"cabinId":%d,"checkIn":"%s","checkOut":"%s","guests":%d,
                 "guestName":"Test Guest","phone":"0240000000"}
                """.formatted(cabinId, checkIn, checkOut, guests);
    }
}