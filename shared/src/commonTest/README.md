# Shared tests

Model tests under `kotlin/org/cenanaec/shared/model` cover validation, team-scoped
membership, updates, publication state, and event scheduling across midnight and
daylight-saving transitions. Scheduling tests also cover half-open availability
intervals, team scope, position validation, and assignment response resets.
`:shared:jvmTest` runs common tests without an emulator;
the configured Android host and iOS simulator targets run the same suite.

Repository result tests verify success mapping, failure propagation, and exception/
cancellation transparency. Repository implementation behavior is tested when CHU-20
introduces fake/local storage.
