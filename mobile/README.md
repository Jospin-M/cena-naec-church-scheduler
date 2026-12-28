# CENA NAEC mobile client

The Kotlin Multiplatform client shares Compose screens and scheduling logic across
Android and iOS. It supports fictional in-memory data and a local scheduling API.
Member screens cover availability, published assignments and responses. Leader
screens cover team management, event editing, assignments and publication.
See the [project overview](../README.md) and [development roadmap](../docs/roadmap.md).

## Layout and boundaries

| Directory | Responsibility |
| --- | --- |
| `shared/` | Platform-independent Kotlin code; Android, iOS device/simulator, and JVM test targets |
| `composeApp/` | Shared Compose UI and the iOS `ComposeUIViewController` entry point |
| `androidApp/` | Android application host; AGP 9 provides built-in Kotlin support |
| `iosApp/` | SwiftUI host and XcodeGen project specification |
| `gradle/` | Version catalog and Gradle wrapper |

Dependencies flow from `androidApp` to `composeApp` to `shared`. The iOS host links
the `ComposeApp` framework. Keep domain and repository code in `shared/commonMain`,
UI in `composeApp/commonMain`, and platform APIs in platform source sets. Do not
import Android SDK or Apple framework classes in `commonMain`.

See [shared domain model conventions](docs/domain-models.md) for the CHU-17 fields,
validation rules, membership roles, and event time handling. Android core library
desugaring supports the date/time dependency on API 24/25.

See [repository contracts](docs/repository-contracts.md) for observable reads,
suspending writes, consistency rules, and failure handling. Fake implementations
are implemented in CHU-20; see [local repository usage](docs/local-repositories.md)
for deterministic demo data and simulated failures.

See [shared state holder usage](docs/state-holders.md) for loading/error states,
observable updates, mutations, retry, and lifecycle ownership.

See [dependency injection](docs/dependency-injection.md) for session repository bindings,
screen holder factories, platform entry points, and replacing implementations in tests.

See [platform boundaries](docs/platform-boundaries.md) for injected clock/time-zone context,
system/test adapters, source-set placement, and the common-source architecture guard.

## Prerequisites

- JDK 21 to launch the Gradle wrapper. The checked-in daemon criteria request JDK 25,
  which Gradle can provision. App bytecode targets Java 17.
- Android Studio with Android SDK Platform 36 and Build Tools 36.0.0.
- For iOS: macOS, Xcode 26, command-line tools, and XcodeGen.

Versions are pinned in `gradle/libs.versions.toml` and the Gradle wrapper.
No system Gradle installation is required. Initial builds download dependencies.
Demo mode runs with fictional data without backend configuration or credentials.
The provisional application ID is `org.cenanaec.app`; confirm it before publishing.

## Android setup and execution

Run Gradle commands from `mobile/`. To install the in-memory demo on an emulator or
connected Android device, run the following in PowerShell:

```powershell
.\gradlew.bat :androidApp:installDebug '-PcenaApiBaseUrl='
```

### Connect to the scheduling API

Start SQL Server, then run the backend development seed and the **http** launch profile. The Android debug build defaults to `http://10.0.2.2:5196`, which routes emulator requests to the host machine. See [backend setup and seed instructions](../backend/README.md).

To open leader workflows with the seeded Worship team, install from the `mobile` directory:

```powershell
.\gradlew.bat :androidApp:installDebug -PcenaApiUserId=leader-1 -PcenaApiRole=LEADER
```

To test Thursday of Transformation, rerun the backend development seed and install as the seeded Pastoral leader:

```powershell
.\gradlew.bat :androidApp:installDebug -PcenaApiTeamId=pastoral -PcenaApiUserId=pastoral-leader -PcenaApiRole=LEADER
```

Thursday of Transformation appears in the Create/Edit Event type picker. Manage Team → Roles lists assignment positions, including the seeded Pastoral Host position.

The default identity is `member-1` with the `MEMBER` role. Set `-PcenaApiTeamId=worship` to choose the active team and `-PcenaApiBaseUrl=https://your-api.example` to point at a different host. An explicitly empty URL selects the in-memory demo. Android release builds require an explicit API URL to select remote mode and keep the operating system's cleartext restrictions.

For iOS, set `CENA_API_BASE_URL` in the Xcode Run scheme to a reachable API origin, using a trusted HTTPS endpoint for devices. The optional `CENA_API_USER_ID`, `CENA_API_TEAM_ID`, and `CENA_API_ROLE` environment variables select the same development session. An unset origin selects the demo.

The remote session covers roster and position reads, team roles, Event List and Event Details, Create/Edit Event with assignment changes, publication, upcoming event deletion, availability, and member scheduling and responses. The Phase 4 API has no account profile writes, email allowlists, or general-purpose deletion for teams, members, positions, or slots. Use the seeded member or leader identity with the local API, which runs without authentication.

For a live JVM integration check, set `CENA_LIVE_API_URL` to a seeded development API and run `.\gradlew.bat :shared:jvmTest`. The live test creates scheduling records in that database.

### Build and install

Open the `mobile/` directory in Android Studio and select JDK 21 as the Gradle JDK.
Set `JAVA_HOME` to the same JDK for terminal builds. Configure the SDK with
`ANDROID_HOME` or an ignored `local.properties` file:

```properties
# Use your actual SDK path. Forward slashes also work on Windows.
sdk.dir=C:/Users/YOUR_USER/AppData/Local/Android/Sdk
```

On Windows (PowerShell):

```powershell
.\gradlew.bat --version
.\gradlew.bat :androidApp:assembleDebug
.\gradlew.bat :androidApp:installDebug
adb shell am start -n org.cenanaec.app/org.cenanaec.android.MainActivity
```

On macOS/Linux, use `./gradlew` in place of `.\gradlew.bat`. Start an emulator or
attach a device before `installDebug`. The APK is produced in
`androidApp/build/outputs/apk/debug/`. Select the `androidApp` run configuration
in Android Studio to launch directly.

## Verification and formatting

```powershell
.\gradlew.bat :shared:jvmTest :shared:testAndroidHostTest :androidApp:lintDebug :androidApp:assembleDebug
.\gradlew.bat checkCommonBoundaries
```

Place common tests in `shared/src/commonTest/kotlin`; they execute on the JVM and
Android host test target. Name tests after observable behavior and expected results.
Common tests cover model validation, team-scoped roles, profile updates, event
publication, overnight scheduling, and daylight-saving transitions.
`checkCommonBoundaries` verifies source architecture. iOS tests require macOS:

```sh
./gradlew :shared:iosSimulatorArm64Test
```

Dependency locking is enabled for resolved project configurations. When deliberately
updating dependencies, run the verification commands with `--write-locks` and review
the resulting `gradle.lockfile` changes. Resolve and lock Apple configurations on a Mac.

Also update each changed module's full dependency report so IDE-sync configurations
are locked, including runtime and source-set metadata configurations that a build may skip:

```powershell
.\gradlew.bat :shared:dependencies --write-locks
.\gradlew.bat :shared:dependencies
```

The second command verifies resolution without rewriting locks. Check its report for
`FAILED` entries, since dependency reports can complete even when a configuration fails.
Repeat for other modules whose dependencies changed. A "not part of the dependency
lock state" error requires updating the lockfile; adding Maven repositories will not
repair that mismatch.

`.github/workflows/build.yml` runs the architecture check, Android lint, shared JVM
and Android host tests, and the Android debug APK build. On pull requests and
pushes to `main`, an Apple Silicon runner also executes the shared iOS simulator
tests and builds the SwiftUI host through XcodeGen and Xcode without signing.

With an emulator or device attached, run the Android UI suite to verify member
and leader navigation, Back behavior, Settings routes, and the shared screen
components.

```powershell
.\gradlew.bat :androidApp:connectedDebugAndroidTest
```

Use Android Studio/IntelliJ **Code > Reformat Code** for Kotlin and Gradle scripts;
the committed `.editorconfig` selects Kotlin official style, four-space indentation,
and LF line endings. Run Android lint with `./gradlew :androidApp:lintDebug`.

## iOS build path

The committed `iosApp/project.yml` is the source of truth for the Xcode project.
On a Mac, install XcodeGen (`brew install xcodegen`), select Xcode with
`sudo xcode-select -s /Applications/Xcode.app/Contents/Developer`, and configure
`JAVA_HOME` for JDK 21. Configure the Android SDK as above: Gradle configures the
Android modules even when building an Apple framework.

```sh
chmod +x gradlew
cd iosApp
xcodegen generate
open CenaNaec.xcodeproj
```

Select the `CenaNaec` scheme and an Apple Silicon iOS simulator, then Run. The
pre-build phase invokes `:composeApp:embedAndSignAppleFrameworkForXcode`; Xcode
supplies the SDK, architecture, and configuration. For a command-line simulator build:

```sh
xcodebuild -project CenaNaec.xcodeproj -scheme CenaNaec \
  -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' \
  -configuration Debug CODE_SIGNING_ALLOWED=NO build
```

`iosArm64` targets devices and `iosSimulatorArm64` targets Apple Silicon simulators.
Intel Mac simulators are not configured. Device builds require selecting a development
team in Xcode. A standalone framework can be built with
`./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64` from `mobile/`.
Windows cannot compile or validate Apple targets.

## Shared visual theme

The app uses a shared light `CenaTheme` with bundled Inter fonts and the approved
Figma colors, typography, spacing, and shapes. See [theme mapping and design gaps](docs/design/theme.md)
for source links, context-specific tokens, and the Material compatibility adapter.

See [reusable buttons](docs/design/buttons.md) for primary, secondary and destructive
actions, caller-owned state, design defaults and Android interaction tests.

See [reusable form fields](docs/design/form-fields.md) for text/password inputs,
validation messages, focus and IME behavior, design defaults and Android tests.

See [cards and list items](docs/design/cards-and-list-items.md) for Figma-matched
Home, Schedule, Events, roster, management, assignment and Settings components.

See [bottom navigation](docs/design/bottom-navigation.md) for the five Figma variants,
typed selection, localized labels, safe-area behavior and Android verification.

See [role-aware navigation](docs/design/role-aware-navigation.md) for fake member/leader
sessions, guarded routes/actions, independent tab stacks and saveable screen state.

See [screen layout conventions](docs/design/screen-layout.md) for source gutters,
scrolling, pinned bars and safe-area ownership.

See [shared read states](docs/design/read-states.md) for loading, empty, error,
and content slots that preserve successful data during refresh.

See [Home](docs/design/home.md) for the launch screen, demo assignment selection,
and guarded navigation to Schedule and event details.

## Configuration and security

Keep `local.properties`, signing files, provisioning profiles, credentials, and build
output out of Git. Build properties and scheme variables select development identities.
Use remote mode with the local development API and fictional data. Keep the Google
Places key on the backend. Production identity and signing are future work.
## Sign in to the secured scheduling API

Use a public-client app registration in the **CENA Customers** external tenant for the mobile app. In **Authentication**, add a **Mobile and desktop applications** custom redirect URI of `org.cenanaec.app://oauth/callback`. Enable mobile and desktop flows and native authentication. The desktop smoke-test registration uses its own loopback callback.

Add the scheduling API's delegated `scheduling.access` permission and grant tenant admin consent. Add the mobile registration to `CENA-Customer-Sign-In`, which supplies both email/password and Google. Keep Google's federation credentials and callback on the tenant configuration.

Start the backend with secured authentication and use an HTTPS API origin reachable from the test device. The device must trust the certificate and the URL must match the certificate's hostname. Deploy the backend version that exposes `GET /me`, which supplies the signed-in account and its authorized teams.

For Android, pass the mobile registration's **Application (client) ID** when building:

```powershell
.\gradlew.bat :androidApp:installDebug "-PcenaEntraClientId=<mobile-client-id>" "-PcenaApiBaseUrl=https://<api-host>:<port>"
```

For iOS, regenerate the project with XcodeGen and set `CENA_ENTRA_CLIENT_ID` and `CENA_API_BASE_URL` in the Xcode Run scheme's environment before launching.

Use a customer test account enrolled in a scheduling team for the full smoke test. Sign in using the email and password fields, confirm the account's team opens, then open Schedule as a team member. Sign out from Settings, tap **Continue with Google**, and select **Sign in with Google** in the hosted browser. Confirm the same team and Schedule checks with the Google user's own team membership. Both flows use Entra access tokens for API requests. The app holds the token in memory and asks the user to sign in again when it expires.

See the [Phase 6 smoke test](../docs/phase-6-smoke-test.md) for the two-account scheduling workflow and outage cases.

### Scheduling data and the device cache

Ktor serves the shared repository contracts in the role Retrofit plays in Android Basics with Compose Unit 5. Room KMP applies the Unit 6 SQLite and Room concepts to all mobile targets. The existing Android preferences and iOS user-defaults adapters store lightweight settings.

SQL Server is the scheduling source of truth. After the API verifies the account and team, the member's Room cache can provide upcoming published events, their own schedule and event availability, and position labels during a transient outage. Saved content shows a UTC last-update time and is read-only. The disk fallback expires after 24 hours. An in-memory GET cache reuses recent responses for up to 30 seconds. Explicit refresh, returning to a scheduling screen, resuming the app, and successful writes revalidate reads. Sign-out and explicit loss of access purge the account's snapshot scope.

An offline write fails visibly and can be retried when the service returns. After a timed-out event creation, refresh the event list and check whether the event exists before submitting again. A cold start requires online sign-in before opening the account's saved data.
