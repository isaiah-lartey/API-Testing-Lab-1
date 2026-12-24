# Kakum Lodge API tests

Automated tests for the [Kakum Lodge booking API](https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1). The tests call a running API over HTTP and never change its code.

- [Latest Allure report](https://isaiah-lartey.github.io/API-Testing-Lab-1/)
- [Sample report](docs/index.html)
- [Test plan](TESTPLAN.md)
- [Test note and rationale](TESTNOTE.md)

## What you need

| Tool | Used for |
|---|---|
| Git | Getting the code |
| Java 21 and Maven | Running the API and the tests (check with `java -version` and `mvn -version`) |
| Docker Desktop | Running the tests in a container |
| Postman | Exploring the API by hand |

## Run the tests

1. Start the API in one terminal and leave it running:

```bash
git clone https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1.git
cd Spring-Fundamentals-Lab-1
mvn spring-boot:run
```

2. Run the tests in a second terminal:

```bash
git clone https://github.com/isaiah-lartey/API-Testing-Lab-1.git
cd API-Testing-Lab-1
mvn clean test
```

`BUILD SUCCESS` means every test passed. To test another address, add `-Dapi.baseUri=http://host:port`.

## Run in Docker

```bash
docker build -t kakum-api-tests .
docker run --rm kakum-api-tests
```

The exit code is 0 only if every test passes. On Linux, add `--add-host=host.docker.internal:host-gateway` to `docker run`.

## Explore with Postman

Import `postman/kakum-api.postman_collection.json` and `postman/kakum-local.postman_environment.json`, select the `kakum local` environment, and run the whole collection in order.

## Pipeline

Every push starts the API, runs the tests in Docker, uploads the `test-results` artifact and builds the report. Pushes to `main` also publish the report to GitHub Pages. A failing test fails the run.

> [!NOTE]
> Commits `d006728` and `a198ec5` are a deliberate break and its revert, to show that the pipeline fails on a failing test.


## Project layout

| Path | Contents |
|---|---|
| `src/test/java/.../support` | Shared request setup, test data and the concurrency helper |
| `src/test/java/.../apitests` | Tests, one class per feature |
| `src/test/resources/schemas` | Response shapes |
| `.github/workflows` | Pipeline |

## Add a test

1. Extend `ApiTest` and send requests with `given().spec(SPEC)`.
2. Create your own cabin with `TestData.newCabin`, and use new UUIDs for reservations.
3. Check the status, the body and the resulting state.
4. Run `mvn clean test` twice against the same running API.