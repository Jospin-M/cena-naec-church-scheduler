# Repository Guidelines

## Project Structure & Module Organization

The project uses Kotlin Multiplatform and Compose Multiplatform. `shared/` contains shared Kotlin code and common tests; `composeApp/` contains shared Compose UI and the iOS framework entry point; `androidApp/` is the Android application host; `iosApp/` contains the SwiftUI host and XcodeGen specification. `gradle/` holds the version catalog and wrapper. Keep platform APIs out of `commonMain`. Place contributor documentation at the repository root.

## Build, Test, and Development Commands

Use JDK 21 and the committed Gradle wrapper. On Windows run `.\gradlew.bat :androidApp:assembleDebug` to build, `:androidApp:installDebug` to install, `:shared:jvmTest :shared:testAndroidHostTest` to test shared code, and `:androidApp:lintDebug` to lint. On macOS/Linux use `./gradlew`. See `README.md` for Android SDK setup and the macOS/XcodeGen iOS build path.

When adding the initial application, document the exact commands for dependency setup, local execution, building, and testing in `README.md`. Commit build wrappers and lockfiles when supported so contributors can reproduce the environment.

## Coding Style & Naming Conventions

For UI work in this project, use the Figma draft
[CENA/NAEC - Mobile App UI](https://www.figma.com/design/kRYj6Vwvf1PWp9oblWo56g/CENA-NAEC---Mobile-App-UI)
as the visual source of truth. Inspect the relevant page and component design context
and screenshot before implementing or changing a component. Form fields follow the
Authentication page (`0:1`), including its in-field hints, source assets, typography,
colors and geometry. Reuse the shared theme where it matches that source; do not
substitute generic Material styling or invented assets for observed Figma designs.

Follow the standard conventions of the language and framework introduced by the project. Use consistent indentation within each file, descriptive names, and small, focused modules. Avoid mixing unrelated formatting changes with functional changes. Add formatter or linter configuration alongside the first source files, and document how to run it.

Add detailed KDoc to every Kotlin method and function you write, including private
helpers, overrides, and test functions. Explain its purpose and behavior; document
parameters and return values with `@param` and `@return` where applicable. Describe
relevant validation, errors and exceptions, side effects, coroutine cancellation,
and lifecycle or concurrency requirements. Keep KDoc accurate when changing code,
and explain meaningful behavior rather than merely restating the function name.

## Testing Guidelines

Shared tests use `kotlin.test` in `shared/src/commonTest/kotlin`; run them with `:shared:jvmTest` and the Android host test task. No coverage threshold is configured. Add appropriate automated tests when introducing application behavior. Use descriptive test names that state the behavior and expected outcome. Run applicable checks before submitting changes; Apple compilation and simulator tests require macOS.

## Commit & Pull Request Guidelines

Before working on a new Linear issue, create and switch to a dedicated issue branch,
for example `chu-18-availability-position-assignment-models`. Do not include `codex`
in branch names. Preserve unrelated local changes.

There is no commit history from which to infer a message convention. Use concise, imperative commit subjects, such as `Add application scaffold`, and keep each commit focused on one change.

Commit your changes and open a pull request when work is complete. Run applicable
checks first, review the diff, and stage only files belonging to the task. Push the
dedicated branch and create the pull request against the appropriate base branch.
Report the commit, pull request link, validation results, and any remaining limitations
in the completion response. Do not merge the pull request unless explicitly asked.

Pull requests should explain the purpose, summarize behavior changes, and report validation performed. Link related issues when available. Include screenshots for visible UI changes and identify any setup steps or checks that could not be completed.

## Security & Configuration

Do not commit credentials, access tokens, or machine-specific configuration. Add suitable ignore rules as tooling is introduced, and document required configuration with safe example values.
