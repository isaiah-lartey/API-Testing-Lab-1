# AI usage statement

## 1. Tools
DeepSeek and Claude, December 2026.

## 2. What they were used for
- DeepSeek summarised SE07 chapters 0–11, mapped them to lab tasks, drafted an early `TESTPLAN.md`, and explained Postman, REST Assured, JSON Schema, Docker, GitHub Actions and Allure.
- Claude drafted the current test plan, `pom.xml`, tests, schemas, Postman collection, Dockerfile, workflow, README and test note.
- I created the repository, ran the first Postman request, added the files, ran and committed them, and completed the Test Automation University REST Assured course (cert 0b1fb51e) independently.

## 3. What I verified, and how
- API baseline: `mvn clean test` in `Spring-Fundamentals-Lab-1`, 112 tests, 0 failures (17 Dec).
- Suite: `mvn clean test` against the running API, 93 tests, 0 failures.
- `Accept: application/xml` returns `406`, observed in Postman.
- Docker: exit code 0 when green, 1 with a broken assertion.
- Pipeline: `d006728` broke one assertion (1 failure), and `a198ec5` reverted it.
- Postman: checked the retry, overlap and history responses.
- Allure: CI artifact shows 93 passed with HTTP exchanges attached.
- Pipeline requirements checked against SE07 Start Here Ch 4 and Learning Path Ch 10.

## 4. What I rejected or corrected
- Availability tests sent dates as JSON objects (7 failures, some false passes). Fixed by sending strings.
- A test expected a field name for missing `guests`. The API returns none.
- CI could not upload root-owned results. Fixed in `8cab187`.
- Kept the API source and the Postman generator script out of the test repository.
- Required no hardcoded test data.
- Had wording about unfinished work removed from `TESTPLAN.md`.

## 5. What I own
I can explain and defend every part of this submission.