package com.kakum.apitests;

import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.notNullValue;

import io.qameta.allure.Feature;
import com.kakum.apitests.support.ApiTest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Feature("Cabins")
class CabinTest extends ApiTest {

    private static final String CABIN_SCHEMA = "schemas/cabin.json";
    private static final String ERROR_SCHEMA = "schemas/api-error.json";
    private static final long UNKNOWN_ID = 999_999_999L;

    private static Map<String, Object> validBody() {
        var body = new LinkedHashMap<String, Object>();
        body.put("name", "Test cabin " + UUID.randomUUID());
        body.put("sleeps", 2);
        body.put("nightlyRate", 500);
        return body;
    }

    @Test
    void seedCabinsCanBeListedAndRead() {
        given().spec(SPEC)
        .when().get("/api/cabins")
        .then().statusCode(200).body("id", hasItems(1, 2, 3));

        given().spec(SPEC)
        .when().get("/api/cabins/{id}", 1)
        .then().statusCode(200)
                .body(matchesJsonSchemaInClasspath(CABIN_SCHEMA))
                .body("id", equalTo(1));
    }

    @Test
    void ownCabinCanBeCreatedUpdatedAndDeleted() {
        var body = validBody();
        var response = given().spec(SPEC).body(body)
                .when().post("/api/cabins")
                .then().statusCode(201)
                        .body(matchesJsonSchemaInClasspath(CABIN_SCHEMA))
                        .extract().response();
        int id = response.path("id");
        response.then().header("Location", endsWith("/api/cabins/" + id));

        body.put("sleeps", 4);
        given().spec(SPEC).body(body)
        .when().put("/api/cabins/{id}", id)
        .then().statusCode(200);

        given().spec(SPEC)
        .when().get("/api/cabins/{id}", id)
        .then().body("sleeps", equalTo(4));

        given().spec(SPEC)
        .when().delete("/api/cabins/{id}", id)
        .then().statusCode(204);

        given().spec(SPEC)
        .when().get("/api/cabins/{id}", id)
        .then().statusCode(404);
    }

    @ParameterizedTest(name = "{1} {0}")
    @CsvSource({
            "name,        missing",
            "name,        blank",
            "sleeps,      zero",
            "nightlyRate, missing",
            "nightlyRate, negative"
    })
    void invalidFieldIsRefusedAndNamed(String field, String mode) {
        var body = validBody();
        switch (mode) {
            case "missing" -> body.remove(field);
            case "blank" -> body.put(field, "");
            case "zero" -> body.put(field, 0);
            case "negative" -> body.put(field, -1);
            default -> throw new IllegalArgumentException(mode);
        }

        given().spec(SPEC).body(body)
        .when().post("/api/cabins")
        .then().statusCode(400)
                .body(matchesJsonSchemaInClasspath(ERROR_SCHEMA))
                .body("fields." + field, notNullValue());
    }

    @ParameterizedTest
    @CsvSource({"GET", "PUT", "DELETE"})
    void unknownCabinIs404(String method) {
        var request = given().spec(SPEC);
        if (method.equals("PUT")) {
            request.body(validBody());
        }

        request.when().request(method, "/api/cabins/{id}", UNKNOWN_ID)
                .then().statusCode(404).body(matchesJsonSchemaInClasspath(ERROR_SCHEMA));
    }
}