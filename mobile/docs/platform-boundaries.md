# Platform abstraction boundaries (CHU-23)

`ClientEnvironment` in `shared/platform` is the injected port for the device's current
wall-clock instant and time zone. It exposes only common Kotlin/Kotlinx types. Shared
features obtain it from `ClientDependencies.environment` rather than reaching into
platform SDKs, reading system globals, or assuming a fixed device time zone.

## Implementations and ownership

- `SystemClientEnvironment` is the single adapter that directly accesses the system
  clock and current zone. It delegates to Kotlin's portable implementations, so this
  capability needs no duplicated Android/iOS expect/actual wrappers. Zone reads query
  the provider each time, reflecting later settings changes.
- `FixedClientEnvironment(instant, timeZone)` supports deterministic feature scenarios
  and tests. It never consults the machine clock or time-zone configuration.
- `ClientDependencies` accepts an environment in its constructor and local/demo factories.
  The default is a fresh system adapter; callers may supply a fixed or custom port.
  The graph owns no clock subscription, coroutine job, Activity, or UIKit object.

```kotlin
val environment = FixedClientEnvironment(
    Instant.parse("2026-11-01T07:30:00Z"),
    TimeZone.of("America/Edmonton"),
)
val graph = ClientDependencies.demo(environment)
val now = graph.environment.now()
val zone = graph.environment.currentTimeZone()
```

These methods read context only: they do not mutate events or infer availability.
Wall-clock time can move backward after device corrections; use a monotonic time source
for elapsed-performance timing. Existing events continue to use their stored explicit
zone. Demo seed timestamps remain deterministic and do not read the environment.

The shared module exports kotlinx-datetime as an API dependency because `TimeZone` is
part of public model and environment signatures. Android API 24/25 still uses the app's
existing core-library desugaring configuration.

## Code placement

| Code | Allowed dependencies |
| --- | --- |
| `shared/commonMain` models and repositories | Common Kotlin types, common library APIs, and explicit domain/port inputs |
| `shared/commonMain/platform` ports | Common types and portable implementations; no Android, UIKit, or Foundation objects |
| `shared/commonMain/platform/system` | Narrow adapter containing portable system clock/zone calls |
| `shared/commonMain/di` | Composition root choosing concrete common implementations |
| `composeApp/commonMain` | Shared Compose UI and the supplied session graph |
| `shared/androidMain`, `shared/iosMain` | Future adapters requiring their target's SDK |
| Android app / iOS controller entry points | Platform lifecycles and graph ownership, not shared business rules |

New platform capabilities should introduce narrow ports only when a feature needs them.
An Android Context or Foundation object belongs inside a target-specific adapter, not
in common interfaces or domain records. Do not add placeholder notification, calendar,
authentication, or storage services merely to populate a platform container; those
features are outside the Phase 2 scope. State holders retain caller-supplied lifecycle
scopes rather than creating platform dispatchers or global scopes.

## Automated enforcement

`checkCommonBoundaries` scans production and test common source sets. It rejects:

- Platform-only SDK imports, including Android/Java/Foundation namespaces and Android activity APIs.
- Direct system clock/current-zone access outside the approved system adapter.
- Shared core imports of UI, state holders, or DI, preserving the direction of dependencies.

The scan is a lightweight source guard, not a full Kotlin dependency analyzer or security
boundary. It complements target compilation; aliases and future library API changes may
require extending its rules. Keep the adapter allowlist narrow when adding capabilities.

Common tests verify fixed context, clock corrections, repeated zone reads, exception
propagation, and injectable graph bindings. JVM and Android host tests can run on Windows;
iOS compilation and execution still require macOS/Xcode.
