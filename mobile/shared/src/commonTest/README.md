# Shared tests

`model/IdentifierTest.kt` covers shared String ID validation across all model ID fields,
entity-specific diagnostics, exact input preservation, and nullable unfilled assignees.

Model tests under `kotlin/org/cenanaec/shared/model` cover validation, team-scoped
membership, updates, publication state, and event scheduling across midnight and
daylight-saving transitions. Scheduling tests also cover half-open availability
intervals, team scope, position validation, and assignment response resets.
`:shared:jvmTest` runs common tests without an emulator;
the configured Android host and iOS simulator targets run the same suite.

Repository result tests verify success mapping, failure propagation, and exception/
cancellation transparency. CHU-20 integration tests in `repository/local` cover all six
interfaces, observations, references, atomic failures, races, and cancellation.

CHU-21 tests in `state` cover state holder loading/content/error behavior, retry,
read/write cancellation, parent lifecycles, duplicate writes, scope guards, and
updates shared between event and member holders.

CHU-22 tests in `di` cover repository binding replacement, shared session data, isolated
graphs, fresh state-holder lifetimes, and factory input validation.

CHU-23 tests in `platform` verify deterministic time/zone adapters, live-source delegation,
clock corrections, exception propagation, and injectable session environment bindings.
