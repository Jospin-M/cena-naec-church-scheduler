# Shared domain models (CHU-17 and CHU-18)

Models live in `org.cenanaec.shared.model` in `shared/src/commonMain/kotlin`.
They have no Android or Apple imports, no clocks or random defaults, no credentials,
and no persistence or wire-format annotations. Constructors and `copy` enforce
the same validation rules.

CHU-17 specifies model names but no field schema. The choices below are initial
client-domain assumptions, not an approved server contract. Keep future API DTOs
and mapping separate from these models.

| Model | Fields and rules |
| --- | --- |
| `User` | Typed ID, non-blank display name, optional non-blank email. Email syntax and verification belong to account workflows. |
| `Team` | Typed ID, non-blank name, optional description. |
| `TeamMembership` | User ID, team ID, and `MEMBER` (default) or `LEADER`. Leadership is per team, not global. |
| `Event` | Typed ID, team ID, non-blank title, start/end instants, explicit display time zone, draft/published status, optional description and location. End must be strictly after start. |

IDs are opaque non-blank strings wrapped in distinct `UserId`, `TeamId`, and `EventId`
value classes. Fake repositories can use readable deterministic IDs; future backend
UUIDs also work. Values are preserved rather than trimmed or normalized implicitly.
Display names need not be unique, and profiles without an email are supported.

Events represent individual scheduled occurrences. `kotlin.time.Instant` stores the
unambiguous points in time; `kotlinx.datetime.TimeZone` preserves the display/editing
zone. `duration` measures elapsed time, which can differ from wall-clock time during
daylight-saving transitions. Forms must resolve local date/time input to instants;
the models never assume the device's current time zone.

The Android app enables core library desugaring because `kotlinx-datetime` uses
`java.time` on the JVM and the app supports Android API 24/25. Keep that setting in
any additional Android application host that consumes the shared models.

New events default to `DRAFT`; an updated value can use `EventStatus.PUBLISHED`.
This flag describes data only and does not implement authorization, notifications,
repository publication, or a publication workflow. A membership likewise describes
a role without granting server-side permissions. Repository implementations will
enforce referential integrity and membership uniqueness when CHU-19/20 are implemented.

## Scheduling models (CHU-18)

CHU-18 also specifies model names without a field schema. These are initial domain
assumptions to support fake repositories and scheduling screens:

| Model | Fields and rules |
| --- | --- |
| `Availability` | Typed ID, user ID, team ID, start/end instants, explicit `AVAILABLE` or `UNAVAILABLE` status, optional note. End must be after start. |
| `Position` | Typed ID, team ID, non-blank name, optional description. A position is a scheduling responsibility, not the member/leader permission role. |
| `Assignment` | Typed ID, event ID, position ID, optional assignee ID, and `PENDING`/`ACCEPTED`/`DECLINED` response. An unfilled slot must be pending. |

The new `AvailabilityId`, `PositionId`, and `AssignmentId` follow the existing opaque,
non-blank ID convention. All fields are read-only and model operations return new values.

Availability is a declaration for a half-open interval `[startsAt, endsAt)` scoped
to a team and user. Its `overlaps(event)` method checks the team and temporal overlap;
touching endpoints do not overlap. It does not interpret the declaration's status,
resolve conflicting records, imply full event coverage, or decide whether a user can
be assigned. Missing declarations mean unknown availability. Recurring rules and
local all-day input must be resolved outside this model.

Assignments represent individual slots; multiple slots may reference the same position.
`assignTo(userId)` starts a new pending request, discarding any prior response.
`assignTo(null)` clears the slot, and re-requesting the same user also resets the response.
Constructors and `copy` support loading snapshots; use `assignTo` for reassignment.
No responses are accepted or notifications sent implicitly.

Repositories will validate event/position team consistency, user membership, reference
existence, duplicate records, and scheduling conflicts. These require data beyond a single
model and belong to later issues. No repository, authorization, or publication workflow
is added by CHU-18.

Run model tests with `./gradlew :shared:jvmTest :shared:testAndroidHostTest` (or
`.\gradlew.bat` on Windows). iOS simulator tests require macOS.
