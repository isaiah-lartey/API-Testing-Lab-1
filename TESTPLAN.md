# Kakum Lodge API test plan

Version 1.0 · Last updated 23 Dec 2026 · Owner: Isaiah Lartey

Code links point to the API repo at commit `99939dc` ([Spring-Fundamentals-Lab-1](https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/tree/99939dc)).

## 1. Introduction

Kakum Lodge rents out cabins. Its Spring Boot API lets the front desk manage cabins and bookings, and lets guests reserve a cabin safely over an unreliable connection.

This plan covers the whole API. The business depends on two guarantees:

1. A repeated reserve request never creates a second reservation.
2. A reservation overlapping an existing stay is refused.

Reference: [API design](https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/DESIGN.md) · [OpenAPI spec](https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/openapi.yaml)

## 2. Scope & objectives

**In scope**
- Reservations (new): create, read, list, cancel, history
- Availability (new)
- Front-desk bookings and cabins (existing, must not regress)

**Out of scope**
- Changing the API code
- Authentication (none exists), UI, performance, restarts (data is in memory)
- Seasonal pricing itself. Response schemas allow extra properties, so new pricing fields will not fail unrelated tests.

**Objectives**
1. Prove the two guarantees by state, not only by status code.
2. Check status, headers and body shape for success and error paths.
3. Run on every push and fail the pipeline on any failing test.

## 3. Test approach & technique

- Positive, negative, boundary and edge tests, plus a few concurrent ones for the two guarantees.
- Automated with REST Assured 6 and JUnit 5, written as given/when/then. Postman is used to explore only.
- Assert on status, `Location`, required fields and types (JSON Schema, extras allowed) and the resulting state. No whole-payload equality. No message text.
- Each test creates its own data, so tests can run in any order and on a second run.

**Data rules (no hardcoding)**

| Rule | How |
|---|---|
| Base URL | `-Dapi.baseUri`, default `http://localhost:8080` |
| Reservation id | `UUID.randomUUID()` per test; a retry reuses the same id and body |
| Dates | Future window from a base date plus a per-test offset; no fixed dates |
| Seed data | Seed cabins 1–3 held in one `TestData` helper, never repeated in tests |
| Assertions | By id and computed values; never exact list length or fixed prices |

## 4. Endpoints

| Method | Path | Code |
|---|---|---|
| PUT | `/api/reservations/{id}` | [controller][c-put] · [service][reserve] |
| GET | `/api/reservations/{id}` | [controller][c-get] |
| GET | `/api/reservations?cabinId=` | [controller][c-list] |
| DELETE | `/api/reservations/{id}` | [controller][c-del] · [service][cancel] |
| GET | `/api/reservations/{id}/history` | [controller][c-hist] · [service][hist] |
| GET | `/api/cabins/{cabinId}/availability?from=&to=` | [controller][avail-ctl] |
| GET, POST, PUT, DELETE | `/api/bookings`, `/api/bookings/{id}` | [controller][bk-ctl] |
| GET, POST, PUT, DELETE | `/api/cabins`, `/api/cabins/{id}` | [controller][cb-ctl] |

Error shape for all `400`, `404` and `409` responses: [`ApiError`][handler] with `status`, `message` and `fields`.

## 5. Test cases

Unless a row says otherwise: valid JSON body, `Content-Type: application/json`, generated id, future dates, guests within the cabin's capacity.

### 5.1 The two named tests

| Guarantee | Test | Steps | Proof | Bug it catches |
|---|---|---|---|---|
| Retry never duplicates | `TC-RES-002` | `PUT` same id and body twice | 1st `201`, 2nd `200`. History has one `CREATED`. List holds the id once | Retry creates a second record or a second history event. [Rule][repeat] |
| Overlap refused | `TC-RES-005` | `PUT` a new id on overlapping dates | `409`. `GET` of the new id is `404`. Original unchanged | Overlap check missing or wrong. [Rule][avail-check] |

### 5.2 Reservations

| ID | Endpoint | Scenario | Type | Precondition | Request data | Expected result |
|---|---|---|---|---|---|---|
| TC-RES-001 | PUT `/api/reservations/{id}` | Reserve a free cabin | Positive | Cabin free | New id, valid body | `201`; `Location` ends `/api/reservations/{id}`; reservation schema; `status` CONFIRMED |
| TC-RES-002 | PUT `/api/reservations/{id}` | Retry the same request | Positive | TC-RES-001 done | Same id, same body | `200`; same reservation; no duplicate (see 5.1) |
| TC-RES-003 | PUT `/api/reservations/{id}` | Parallel identical requests | Edge | None | Same id and body, sent together | One `201`, the rest `200`; one record |
| TC-RES-004 | PUT `/api/reservations/{id}` | Same id, different body | Negative | Reservation exists | Same id, other dates or guests | `409`; stored reservation unchanged |
| TC-RES-005 | PUT `/api/reservations/{id}` | Overlapping dates, new id | Negative | Reservation exists | New id, overlapping window | `409` (see 5.1) |
| TC-RES-006 | PUT `/api/reservations/{id}` | Overlap shapes: same range, starts inside, ends inside, contains, one night | Negative | Reservation exists | New id for each shape | `409` each |
| TC-RES-007 | PUT `/api/reservations/{id}` | Same-day turnover | Edge | Reservation exists | Starts on existing check-out, or ends on existing check-in | `201` |
| TC-RES-008 | PUT `/api/reservations/{id}` | Parallel overlapping requests | Edge | None | Different ids, same window, sent together | One `201`, the rest `409` |
| TC-RES-009 | PUT `/api/reservations/{id}` | Dates after a cancellation | Edge | Reservation cancelled | New id, same window | `201` |
| TC-RES-010 | PUT `/api/reservations/{id}` | Retry after cancellation | Edge | Reservation cancelled | Same id, same body | `200`; still `CANCELLED`; not revived |
| TC-RES-011 | PUT `/api/reservations/{id}` | Guests equal capacity | Edge | Cabin sleeps N | `guests` = N | `201`. [Rule][capacity] |
| TC-RES-012 | PUT `/api/reservations/{id}` | Guests over capacity | Negative | Cabin sleeps N | `guests` = N + 1 | `400` |
| TC-RES-013 | PUT `/api/reservations/{id}` | Missing or blank field, `guests` below 1 | Negative | None | Omit or blank each field in turn | `400`; `fields` names the field |
| TC-RES-014 | PUT `/api/reservations/{id}` | Check-out not after check-in | Negative | None | Equal dates, then reversed | `400`. [Rule][date-order] |
| TC-RES-015 | PUT `/api/reservations/{id}` | Check-in in the past | Negative | None | Yesterday | `400`. [Rule][past] |
| TC-RES-016 | PUT `/api/reservations/{id}` | Longest stay | Edge | None | 365 nights, then 366 | `201`, then `400`. [Rule][stay-max] |
| TC-RES-017 | PUT `/api/reservations/{id}` | Unknown cabin | Negative | None | Cabin id not in seed | `404` |
| TC-RES-018 | PUT `/api/reservations/{id}` | Unreadable input | Negative | None | Id not a UUID; broken JSON; no body; bad date format | `400` each |
| TC-RES-019 | GET `/api/reservations/{id}` | Read one | Positive | Reservation exists | Its id | `200`; schema; values match |
| TC-RES-020 | GET `/api/reservations/{id}` | Read a cancelled one | Edge | Reservation cancelled | Its id | `200`; `CANCELLED` |
| TC-RES-021 | GET `/api/reservations/{id}` | Unknown id; id not a UUID | Negative | None | Random UUID; `not-a-uuid` | `404`; `400` |
| TC-RES-022 | GET `/api/reservations` | List and filter | Positive | Reservations on two cabins | None, then `cabinId` | `200`; contains the ids; filter returns only that cabin |
| TC-RES-023 | GET `/api/reservations` | Unknown or non-numeric cabin filter | Edge | None | `cabinId` not in seed; `cabinId=abc` | `200` empty; `400` |
| TC-RES-024 | DELETE `/api/reservations/{id}` | Cancel | Positive | Reservation exists | Its id | `204`; `GET` shows `CANCELLED`. [Rule][cancel] |
| TC-RES-025 | DELETE `/api/reservations/{id}` | Cancel twice | Edge | Already cancelled | Same id | `204`; no second `CANCELLED` event |
| TC-RES-026 | DELETE `/api/reservations/{id}` | Unknown id; id not a UUID | Negative | None | Random UUID; `not-a-uuid` | `404`; `400` |
| TC-RES-027 | GET `/api/reservations/{id}/history` | After create, then cancel | Positive | Created, then cancelled | Its id | `200`; `CREATED` then `CANCELLED`, in order |
| TC-RES-028 | GET `/api/reservations/{id}/history` | After a retry | Edge | TC-RES-002 done | Its id | Still one `CREATED` |
| TC-RES-029 | GET `/api/reservations/{id}/history` | Unknown id; id not a UUID | Negative | None | Random UUID; `not-a-uuid` | `404`; `400` |

### 5.3 Availability

| ID | Endpoint | Scenario | Type | Precondition | Request data | Expected result |
|---|---|---|---|---|---|---|
| TC-AVL-001 | GET `/api/cabins/{cabinId}/availability` | Free window | Positive | Window free | `from`, `to` | `200`; `available` true; `totalPrice` = nights × rate; schema |
| TC-AVL-002 | GET `/api/cabins/{cabinId}/availability` | Taken window | Positive | Reservation exists | Overlapping window | `200`; `available` false; `totalPrice` null; `occupied` lists the stay |
| TC-AVL-003 | GET `/api/cabins/{cabinId}/availability` | Cancelled stay ignored | Edge | Reservation cancelled | Its old window | `available` true |
| TC-AVL-004 | GET `/api/cabins/{cabinId}/availability` | Same-day turnover | Edge | Reservation exists | `from` = its check-out | `available` true |
| TC-AVL-005 | GET `/api/cabins/{cabinId}/availability` | Seeded front-desk booking shows as occupied | Edge | Seed bookings loaded | Window over a seeded booking | `occupied` includes it |
| TC-AVL-006 | GET `/api/cabins/{cabinId}/availability` | Bad dates | Negative | None | `from` = `to`; reversed; missing; bad format | `400` each |
| TC-AVL-007 | GET `/api/cabins/{cabinId}/availability` | Unknown cabin; cabin id not a number | Negative | None | Cabin not in seed; `abc` | `404`; `400` |

### 5.4 Front-desk bookings and cabins (regression)

Each test creates the record it changes or deletes. Seed records are never modified.

| ID | Endpoint | Scenario | Type | Precondition | Request data | Expected result |
|---|---|---|---|---|---|---|
| TC-BKG-001 | POST `/api/bookings` | Create a booking | Positive | None | Valid body | `201`; `Location`; booking schema |
| TC-BKG-002 | GET `/api/bookings`, `/api/bookings/{id}` | Read all and one | Positive | Booking exists | None; its id | `200`; contains the created id |
| TC-BKG-003 | PUT `/api/bookings/{id}` | Update | Positive | Booking exists | Changed `guestName` | `200`; value changed |
| TC-BKG-004 | DELETE `/api/bookings/{id}` | Delete | Positive | Booking exists | Its id | `204`; then `GET` is `404` |
| TC-BKG-005 | POST, PUT `/api/bookings` | Invalid body | Negative | None | Missing or blank fields | `400`; `fields` names them |
| TC-BKG-006 | GET, PUT, DELETE `/api/bookings/{id}` | Unknown id | Negative | None | Id not in store | `404` each |
| TC-BKG-007 | POST `/api/bookings` | Unknown cabin | Negative | None | Cabin not in seed | `404` |
| TC-CAB-001 | GET `/api/cabins`, `/api/cabins/{id}` | Read all and one | Positive | Seed loaded | None; a seed id | `200`; cabin schema |
| TC-CAB-002 | POST, PUT, DELETE `/api/cabins` | Create, update, delete own cabin | Positive | None | Valid body | `201` with `Location`; `200`; `204` |
| TC-CAB-003 | POST `/api/cabins` | Invalid body | Negative | None | Missing or blank fields | `400`; `fields` names them |
| TC-CAB-004 | GET, PUT, DELETE `/api/cabins/{id}` | Unknown id | Negative | None | Id not in store | `404` each |

The actual result and pass/fail status of every case are recorded in the Allure report.

## 6. Environment & tools

| Item | Value |
|---|---|
| API under test | Kakum Lodge API, `http://localhost:8080`, started from the API repo |
| Test project | Maven, Java 21, JUnit 5, REST Assured 6.0.1, JSON Schema validator, all versions pinned |
| Exploration | Postman collection in `postman/` |
| Container | Docker: `docker build`, `docker run`, exit code 0 only if all pass |
| Pipeline | GitHub Actions on every push: start API, run suite, fail on any failure, upload results |
| Report | Allure, generated on every run |

## 7. Deliverables

- This plan, committed before the first test
- Maven REST Assured suite with incremental commits
- Postman collection
- `Dockerfile` and GitHub Actions workflow, with a link to one deliberately red run
- Allure report, with a sample in `docs/`
- Test note: what is covered, what is not, and why each assertion catches a real bug

[c-put]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/controller/ReservationController.java#L67
[c-list]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/controller/ReservationController.java#L84
[c-get]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/controller/ReservationController.java#L96
[c-del]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/controller/ReservationController.java#L109
[c-hist]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/controller/ReservationController.java#L125
[avail-ctl]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/controller/AvailabilityController.java#L45
[bk-ctl]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/controller/BookingController.java#L15-L46
[cb-ctl]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/controller/CabinController.java#L22-L50
[reserve]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/service/ReservationService.java#L51-L58
[cancel]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/service/ReservationService.java#L72-L76
[hist]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/service/ReservationService.java#L78-L80
[repeat]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/service/ReservationService.java#L82-L87
[capacity]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/service/ReservationService.java#L99-L104
[past]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/service/ReservationService.java#L106-L110
[avail-check]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/service/ReservationService.java#L112-L116
[stay-max]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/model/StayTerms.java#L18-L19
[date-order]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/model/DateRange.java#L15-L16
[handler]: https://github.com/isaiah-lartey/Spring-Fundamentals-Lab-1/blob/99939dc/src/main/java/com/kakum/lodge/web/GlobalExceptionHandler.java#L28-L65