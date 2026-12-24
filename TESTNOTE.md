# Test note and rationale

93 tests against the running API.

## The two guarantees

| Guarantee | Tests | Proof |
|---|---|---|
| A retry never duplicates | `repeatedRequestCreatesNoDuplicate`, `parallelIdenticalRequestsCreateExactlyOneReservation` | One reservation in the list, one `CREATED` event, one `201` |
| An overlap is refused | `overlappingRequestWithNewIdIsRefusedAndStoresNothing`, `parallelOverlappingRequestsLetExactlyOneThrough` | `409`, nothing stored for the refused id, one `201` |

## Why the assertions catch bugs

| Assertion | Bug it catches |
|---|---|
| State after a retry, not only the status | A second record behind a `200` |
| Seven overlap shapes and same-day turnover | A wrong date comparison |
| `fields` names the invalid input | Validation removed or misreported |
| `Location` on create | A link to the wrong resource |
| Schemas with required fields and extras allowed | A missing or retyped field, without failing on new pricing fields |

## Findings

- A missing `guests` value returns `400` "Malformed JSON body" with no field name, because the API reads it as a primitive number.

## Data

Tests that write create their own cabins and bookings, and run in random order. Only the cabin read test relies on seed data (cabins 1–3).

## Pipeline proof

A deliberately broken assertion turned the pipeline [red](https://github.com/isaiah-lartey/API-Testing-Lab-1/actions/runs/51326780314), then the commit was reverted. Commits `d006728` (the break) and `a198ec5` (the revert) are intentional.