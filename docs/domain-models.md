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
| `User` | Non-blank String ID, non-blank display name, optional non-blank email. Email syntax and verification belong to account workflows. |
| `Team` | Non-blank String ID, non-blank name, optional description. |
| `TeamMembership` | User ID, team ID, and `MEMBER` (default) or `LEADER`. Leadership is per team, not global. |
| `Event` | Non-blank String ID, team ID, non-blank title, start/end instants, explicit display time zone, draft/published status, optional description and location. End must be strictly after start. |

All IDs are plain `String` properties and arguments. Constructors and `copy` validate
every model ID/reference through `requireNonBlankIdentifier` in `IdentifierValidation.kt`.
The shared predicate also lets repositories reject blank query/deletion IDs with
`INVALID_INPUT`, while model construction throws `IllegalArgumentException`. A null
assignment user ID still represents an unfilled slot; a blank user ID is invalid.

Fake repositories can use readable deterministic IDs and future backend UUID strings
also work. Accepted values are preserved, without trimming or normalization. There
are no wrapper classes, aliases, or `.value` accessors. Field names and repository
reference checks distinguish identifier roles; Kotlin no longer prevents passing one
kind of string ID in place of another. Consumers use `User("member-1", "Sam")` and
`repository.getUser("member-1")` directly. This replaces the earlier typed-ID API.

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
| `Availability` | Non-blank String ID, user ID, team ID, start/end instants, explicit `AVAILABLE` or `UNAVAILABLE` status, optional note. End must be after start. |
| `Position` | Non-blank String ID, team ID, non-blank name, optional description. A position is a scheduling responsibility, not the member/leader permission role. |
| `Assignment` | Non-blank String ID, event ID, position ID, optional assignee ID, and `PENDING`/`ACCEPTED`/`DECLINED` response. An unfilled slot must be pending. |

Scheduling IDs follow the same opaque, non-blank String convention as profile and team
IDs. All fields are read-only and model operations return new values.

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
