# Shared domain models (CHU-17)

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

Availability, positions, assignments, and member responses remain outside CHU-17.
No nested collections or object graphs are needed to connect these three entities.

Run model tests with `./gradlew :shared:jvmTest :shared:testAndroidHostTest` (or
`.\gradlew.bat` on Windows). iOS simulator tests require macOS.
