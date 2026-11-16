# Dependency injection (CHU-22)

`ClientDependencies` in `shared/di` is the explicit session composition root. It uses
constructor injection and interface bindings; there is no global container, service
registration, reflection, or third-party DI framework.

## Bindings and lifetimes

The constructor accepts all six repository interfaces. `ClientDependencies.local(seed)`
creates one isolated CHU-20 store and binds all six views from that store. It defaults
to empty data. `ClientDependencies.demo()` uses the deterministic demo dataset. Create
one graph per client session and keep it stable through recomposition.

The constructor and local/demo factories also accept a `ClientEnvironment` binding.
It defaults to the system time/zone adapter; tests can inject a fixed environment.
See [platform boundaries](platform-boundaries.md) for ownership and code placement.

Factories `profile`, `teams`, `roster`, `events`, `positions`, `availability`,
`assignments`, and `myAssignments` return new CHU-21 state holders. Factories never
cache holders or retain caller scopes. Each holder observes the graph's stable binding
and owns a child job of the supplied screen scope. Close holders on screen disposal;
parent cancellation also stops them. Closing one holder does not close another holder
or destroy repository data. The graph itself creates no coroutine jobs to close.

```kotlin
val dependencies = ClientDependencies.demo()
val member = dependencies.myAssignments("member-1", screenScope)
val event = dependencies.assignments("service-1", eventScreenScope)
// These holders observe the same assignment storage.
```

Factories reject blank String IDs before constructing holders. Non-blank IDs may
refer to records that do not yet exist; repository failures remain visible in holder
state. There is no global selected user/team and no claim of authentication or access
control. Future screen navigation must supply the intended IDs and UI lifecycle scope.

## Platform composition roots

- Android: `CenaNaecApplication.dependencies` lazily creates one demo graph per
  Application instance. `MainActivity` passes it into the shared `App` root, preserving
  fake data across Activity recreation. Process death resets this in-memory data.
- iOS: the existing no-argument `MainViewController()` creates one demo graph before
  constructing its Compose controller. Recomposition keeps it; recreating the controller
  starts a new session. The SwiftUI bridge signature is unchanged.
- Shared Compose: `App(dependencies)` requires an explicit graph and provides it as
  `LocalClientDependencies`. The composition local is a context key, not a global graph.
  Access outside a provider fails immediately rather than silently allocating new stores.

The placeholder UI remains visually unchanged. Later screens can obtain bindings from
the composition root and create holders with screen-owned scopes. DI does not implicitly
create holders, launch observers, select demo users, or add navigation behavior here.

## Replace implementations

Construct `ClientDependencies(users, teams, events, availability, positions, assignments)`
with test doubles or future remote interfaces. State-holder code needs no change.
Custom bundles must ensure their repository implementations share consistent backing
data and policies; the graph does not validate a remote service or rewrite implementations.
Do not mix independent local stores and expect cross-record validation to coordinate them.

## Verification

Common tests verify all factory bindings, shared writes across screens, fresh holder
lifetimes, isolated sessions, constructor overrides, and blank factory argument validation.
No third-party DI libraries are added. The Android composition root declares a direct
dependency on `shared`, because it imports the graph's type; Android lock configurations
are refreshed to include that binding's compile dependencies.

```powershell
.\gradlew.bat checkCommonBoundaries :shared:jvmTest :shared:testAndroidHostTest :androidApp:assembleDebug
```

Android build validation checks the manifest/Application and Compose root wiring. iOS
controller compilation/execution requires macOS/Xcode and must be verified there.
