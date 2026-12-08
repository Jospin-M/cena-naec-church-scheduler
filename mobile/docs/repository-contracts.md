# Shared repository contracts (CHU-19)

Interfaces and result types live in `org.cenanaec.shared.repository` in commonMain.
CHU-19 has no detailed API specification, so these are initial client contracts
based on the Phase 2 screens and the CHU-17/18 domain models. CHU-20 supplies the
deterministic fake/local implementations, now described in [local repositories](local-repositories.md).
No backend, database, authentication,
DI container, or UI state holder is implemented here.

## API coverage

| Interface | Reads | Writes |
| --- | --- | --- |
| `UserRepository` | Observe/get a user profile | Save profile |
| `TeamRepository` | Observe a user's teams and a team's membership roster; get team | Save team; save/remove membership |
| `EventRepository` | Observe events for a team; get event | Save, publish, remove event |
| `AvailabilityRepository` | Observe declarations for a user in a team | Save/remove declaration |
| `PositionRepository` | Observe positions for a team | Save/remove position |
| `AssignmentRepository` | Observe event slots or a user's assignments across teams | Save/remove slot; respond as its current assignee |

All APIs use plain String IDs and domain models. Blank identifier arguments return
`INVALID_INPUT` (or emit that failure for observations); missing non-blank keys return
`NOT_FOUND` as described below. Models reject blank own/reference IDs at construction.
Public observation types use
`kotlinx.coroutines.flow.Flow`, so coroutines-core is an API dependency of shared.
No platform-specific dispatchers or transport DTOs appear in the signatures.

## Shared behavior required of implementations

- Suspending methods must not block the caller's thread. Implementations own their
  execution context and propagate cancellation, including cancellation during writes.
- Reads and writes return `RepositoryResult.Success(value)` or an expected
  `RepositoryResult.Failure(error)`. Successful deletion returns `Success(Unit)`.
  A missing single entity or deletion target is `NOT_FOUND`, not null or silent success.
- `save...` operations create or replace by ID (membership uses team/user as its key).
  IDs are supplied by callers, preserving deterministic fake data. Successful writes
  return the stored value, and subsequent reads/observations reflect that value.
- Each observer emits an initial result and subsequent snapshots for changes affecting
  its query. An existing parent with no matches emits `Success(emptyList())`. A missing
  parent user/team/event emits `NOT_FOUND`. For availability, both the team and user
  must exist; lack of a membership is `INVALID_REFERENCE`.
- Lists are complete snapshots, with unique IDs (roster entries are unique by user ID)
  and deterministic ordering by raw ID string. A team's membership roster sorts by user
  ID. Implementations must not mutate a previously emitted list or stored model.
- Expected read failures are emitted as values; a subscription remains active and may
  emit recovered data. Loading, retry presentation, and UI error text belong to state
  holders. Implementations must not catch downstream collector failures, programming
  errors, or cancellation and relabel them as repository failures.
- Each write is atomic: validation failure leaves storage unchanged and produces no
  success snapshot. Referenced entities must exist. Team memberships must exist for
  availability declarations and assigned users. An assignment's position and event
  must belong to the same team. Moving an existing event, position, or availability
  declaration to another team (or availability to another user) is `CONFLICT`.
- Removing a membership, event, or position with dependent records returns `CONFLICT`;
  callers must remove dependents explicitly. There are no hidden cascades. Profile and
  team deletion are intentionally absent from this first contract.

These are client data consistency rules, not authorization guarantees. A remote
implementation still requires server-side access checks. Event reads include drafts;
member-facing callers filter to published events. Assignment reads include all responses.
Publication changes event status only and sends no notifications.

## Assignment writes and scheduling policy

Creating an assignment requires a `PENDING` response. An existing slot's event and
position cannot change. Saving with a different assignee resets the stored response
to pending; a supplied response for the former assignee is discarded. For the same
assignee, saving may preserve the existing response or reset it to pending (a new
request), but may not set accepted/declined through the general save method.

`respond(id, userId, response)` updates only that existing slot's response. Pending
input is `INVALID_INPUT`. A user other than the current assignee, or an unfilled slot,
is `CONFLICT`; a missing slot is `NOT_FOUND`. Repeating the same accepted/declined
response succeeds unchanged. The response and assignee check must be atomic.

Overlapping availability declarations are retained. Absence of a declaration means
unknown availability. These contracts do not invent a conflict-resolution priority,
reject overlapping events, or prohibit multiple slots for the same position. Such
scheduling policy requires separate product decisions.

## Expected failures

| Error | Meaning |
| --- | --- |
| `NOT_FOUND` | Requested entity or queried parent does not exist |
| `INVALID_INPUT` | Operation arguments violate its documented rules |
| `INVALID_REFERENCE` | A write references missing entities, a missing membership, or mismatched teams |
| `CONFLICT` | Existing dependent data or current state prevents the operation |
| `UNAVAILABLE` | A temporary storage/service failure; callers may retry |

Errors contain no HTTP responses, SQL exceptions, credentials, or localized text.
An implementation chooses the first applicable error when multiple validations fail;
callers should not depend on validation ordering. Unknown defects propagate as exceptions.

`RepositoryResult.map` transforms success data for callers while preserving failures
without invoking the transformation. Exceptions from the transformation, including
cancellation, propagate to the caller. Common tests cover these semantics. Interface
behavior tests live alongside the CHU-20 in-memory implementations.

Run checks with `./gradlew checkCommonBoundaries :shared:jvmTest :shared:testAndroidHostTest`
(use `.\gradlew.bat` on Windows). Apple compilation still requires macOS.

## Remote screen reads

Screen observations share successful API responses in memory for up to 30 seconds.
Concurrent observations reuse an in-flight read of the same route. Successful scheduling
writes clear the cache and refresh observers. Direct reads always call the API, and
failed requests are eligible for retry immediately.
