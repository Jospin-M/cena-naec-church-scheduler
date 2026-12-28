# CENA NAEC

CENA NAEC is a mobile scheduling app for church teams. It gives team leaders a place to plan services and rehearsals, collect availability, and assign people to positions. Members can see their published assignments and confirm or decline them.

The project is under active development. The mobile workflow runs locally with fictional demo data or against the SQL Server-backed Development API. The backend also supports a secured API mode with Microsoft Entra External ID.

Android demo captures: [Home](mobile/docs/design/screenshots/chu-32-home.png),
[Team Roster](mobile/docs/design/screenshots/chu-34-roster.png), and
[Account Settings](mobile/docs/design/screenshots/chu-48-account-settings.png).

## What works today

- **Leader workflow** — Create and edit events, assign members to positions, publish and unpublish events, and delete upcoming events. Manage team membership and scheduling positions.
- **Member workflow** — View the roster, declare event availability, view published assignments in My Schedule, and confirm or decline an assignment.
- **Development integrations** — Switch between in-memory demo repositories and the local API. The API can optionally provide address suggestions through Google Places in Development.

The secured backend supports invitation onboarding and team-scoped permissions. The mobile client signs in with Entra, lets members declare availability for published team events before assignment, and can reopen recently loaded scheduling screens during an outage. See the [Phase 6 verification guide](docs/phase-6-smoke-test.md) and [development roadmap](docs/roadmap.md).

## Architecture

| Area | Responsibility |
| --- | --- |
| [`mobile/shared`](mobile/shared) | Kotlin Multiplatform models, repository contracts, demo and Ktor HTTP implementations, and shared state holders. |
| [`mobile/composeApp`](mobile/composeApp) | Compose Multiplatform screens and navigation, hosted by the Android app and the iOS SwiftUI app. |
| [`backend/ChurchScheduler.Api`](backend/ChurchScheduler.Api) | .NET 10 solution with ASP.NET Core Minimal APIs, application use cases, domain models, EF Core infrastructure, and MSTest tests. |

SQL Server stores team-scoped scheduling records. Foreign keys enforce team consistency, event editor writes group event and assignment changes in a transaction, and an index supports upcoming-event queries by team. The client caches recent API reads within a session and invalidates them after successful writes. See the [API contract and design decisions](backend/README.md) and [mobile architecture and setup](mobile/README.md).

## Run locally

**Android demo.** Install JDK 21, Android SDK Platform 36 and Build Tools 36.0.0, and start an emulator or attach a device. The wrapper uses a JDK 25 Gradle daemon and can provision it on first use. From the repository root in PowerShell:

```powershell
Set-Location mobile
.\gradlew.bat :androidApp:installDebug '-PcenaApiBaseUrl='
adb shell am start -n org.cenanaec.app/org.cenanaec.android.MainActivity
```

Use `./gradlew` on macOS or Linux. See the [iOS build instructions](mobile/README.md#ios-build-path) for the Apple Silicon simulator setup with Xcode and XcodeGen.

**API-backed demo.** Install the .NET 10 SDK and SQL Server 2022 or later. Follow the [database setup and seed instructions](backend/README.md#run-locally), then use the [mobile API setup](mobile/README.md#connect-to-the-scheduling-api) to select a seeded member or leader. SQL Server connection settings and the optional Places key are supplied outside the repository.

## Build and test

Run the backend suite from the repository root:

```powershell
dotnet test backend/ChurchScheduler.Api/ChurchScheduler.Api.slnx
```

Run the shared Android/JVM checks and Android build from `mobile/`:

```powershell
.\gradlew.bat checkCommonBoundaries :shared:jvmTest :shared:testAndroidHostTest :androidApp:lintDebug :androidApp:assembleDebug
```

The [mobile verification guide](mobile/README.md#verification-and-formatting) covers iOS simulator and Android device tests. The [backend guide](backend/README.md#run-locally) explains how to opt in to the SQL Server integration test with a disposable database.
