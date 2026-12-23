package com.kakum.apitests.support;

import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.RestAssured;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;

/** Shared request setup. The base URI comes from -Dapi.baseUri, never from test code. */
public abstract class ApiTest {

    public static final String BASE_URI = System.getProperty("api.baseUri", "http://localhost:8080");

    public static final RequestSpecification SPEC = new RequestSpecBuilder()
            .setBaseUri(BASE_URI)
            .setContentType(ContentType.JSON)
            .setAccept(ContentType.JSON)
            .addFilter(new AllureRestAssured())
            .build();

    static {
        RestAssured.enableLoggingOfRequestAndResponseIfValidationFails();
    }
}