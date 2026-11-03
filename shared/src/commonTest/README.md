# Shared tests

Model tests under `kotlin/org/cenanaec/shared/model` cover validation, team-scoped
membership, updates, publication state, and event scheduling across midnight and
daylight-saving transitions. Scheduling tests also cover half-open availability
intervals, team scope, position validation, and assignment response resets.
`:shared:jvmTest` runs common tests without an emulator;
the configured Android host and iOS simulator targets run the same suite.
