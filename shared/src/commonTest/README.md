# Shared tests

Add `kotlin.test` tests under `kotlin/org/cenanaec/shared` when introducing domain
behavior. `:shared:jvmTest` runs common tests without an emulator; the configured
Android host and iOS simulator targets can run the same suite on their platforms.
