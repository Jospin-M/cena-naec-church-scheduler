# Fake/local repositories (CHU-20)

`org.cenanaec.shared.repository.local.InMemoryRepositories` provides all six CHU-19
interfaces over one private, isolated store. It is suitable for the Phase 2 client
and tests; it does not persist across process restarts or synchronize with a server.

```kotlin
val repositories = InMemoryRepositories(DemoRepositoryData.create())
val users: UserRepository = repositories.users
val assignments: AssignmentRepository = repositories.assignments

// Suspend context:
assignments.respond(
    AssignmentId("assignment-1"),
    UserId("member-1"),
    AssignmentResponse.ACCEPTED,
)
```

Inject the typed `users`, `teams`, `events`, `availability`, `positions`, and
`assignments` properties into consumers. Keep one bundle for a client session so
the interfaces share consistent records. DI configuration and screen state holders
remain in CHU-22 and CHU-21 respectively; this issue does not wire demo data into UI.

## Data and isolation

`InMemoryRepositories()` starts empty. `DemoRepositoryData.create()` supplies two
fictional profiles, a team with member/leader roles, a published service, a later
draft service, a position, explicit availability, and filled/unfilled assignment
slots. IDs, dates, time zone, and contents are fixed; nothing reads the clock or
generates random identifiers. The example emails use `example.com`.

Pass `LocalRepositoryData` to supply custom snapshots. Construction copies collections
and rejects duplicate IDs/membership keys, dangling references, mismatched event/
position teams, and assignments or declarations without memberships. Seed snapshots
may contain accepted/declined assignments, while normal assignment creation requires
pending responses. Construct another instance to reset data; instances never share state.

## Writes and observation

All writes across the six interfaces share a coroutine mutex. Validation and commit
are atomic against the same state. No disk/network IO, thread blocking, or external
callbacks run as part of a mutation. Cancellation is checked before mutation and
after acquiring the mutex. A write already committed before cancellation remains
committed, as with other storage systems.

Read queries use immutable internal snapshots. Observations emit the current query
result and later changed results. Missing-parent errors can recover when the parent
is created, without resubscribing. Lists are sorted by raw identifier, with membership
lists sorted by user ID. Equal query results are suppressed. The underlying StateFlow
conflates rapid changes for slow collectors: it supplies current state, not a log of
every mutation. Previously emitted lists are not modified by subsequent writes.

The implementations follow [the repository contract](repository-contracts.md):
reference validation, immutable ownership, dependency conflicts on deletion, pending
responses on reassignment, atomic assignee checks, idempotent publication/responses,
and no silent cascades. Conflicting availability declarations are retained rather than
inventing a scheduling priority. These checks are not authentication or authorization.

`repositories.setUnavailable(true)` simulates a recoverable outage. Current and new
observers emit `UNAVAILABLE`; reads/writes return that failure, and writes leave all
data unchanged. Set it to `false` to recover existing subscriptions and original data.
Collector exceptions and cancellation propagate; no repository-wide background scope
is created or retained.

## Validation

Common integration tests exercise all six interfaces, live observation, recovery,
ordering, ownership restrictions, references, deletion dependencies, failed-write
atomicity, reassignment/response races, cancellation, and independent repository
instances. Run:

```powershell
.\gradlew.bat checkCommonBoundaries :shared:jvmTest :shared:testAndroidHostTest
```

The same suite is configured for Apple targets but requires macOS to execute there.
