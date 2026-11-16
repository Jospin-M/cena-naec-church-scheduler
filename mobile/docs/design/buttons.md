# Reusable buttons (CHU-25)

![Android gallery of enabled and disabled button variants](screenshots/chu-25-buttons.png)

`composeApp/commonMain` exposes `CenaPrimaryButton`, `CenaSecondaryButton` and
`CenaDestructiveButton` from `org.cenanaec.ui.components`. Render them under
`CenaTheme`. Each accepts localized `label`, `onClick`, `modifier` and `enabled`.

```kotlin
CenaPrimaryButton("Save changes", onClick = onSave, enabled = !saving)
CenaSecondaryButton("Cancel", onClick = onCancel)
CenaDestructiveButton("Delete event", onClick = onDelete, enabled = canDelete)
```

Buttons wrap their content by default; pass `Modifier.fillMaxWidth()` for a full-width
action. Source auth height is a minimum, with wrapping, centered Inter labels and no
line limit. Shared source radius, padding and border measurements come from `CenaTheme`.
Material supplies button semantics, focus, keyboard activation and ripple feedback.
Disabled buttons suppress callbacks. Callers own permissions, busy state, coroutine
scope, errors, navigation, discard behavior and any confirmation. A button never
starts a coroutine or decides whether deletion is authorized.

The primary button uses the recorded auth gradient with a transparent Material surface
above it so the press indication remains visible. Secondary uses an auth-border outline
and input text; destructive uses an outline and Settings action red with explicit action
text. These latter two generic treatments are implementation defaults: the source
handoff does not define universal secondary/destructive roles. They do not introduce a
universal error token or claim to reproduce every screen-specific action geometry.
Disabled appearance uses Material's conventional black 12% fill (primary) and 38% content
and outline. Focus/ripple use Material behavior. These interaction states still need
design review; there is no invented loading spinner or destructive confirmation flow.

## Verification

Android instrumented tests exercise all variants' callbacks, disabled suppression,
hoisted enabled changes and growth at 2x font scale in a narrow column:

```powershell
.\gradlew.bat :androidApp:connectedDebugAndroidTest
```

An emulator or device is required. `captureButtonGallery` also writes
`chu-25-buttons.png` into the app's external files directory for visual review. The
gallery is test-only; the application launch placeholder remains unchanged. Gradle may
uninstall the app after the run, removing this file. To retrieve a gallery, install the
already-built APKs and invoke just the capture test directly, then pull the file:

```powershell
.\gradlew.bat :androidApp:assembleDebug :androidApp:assembleDebugAndroidTest
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
adb install -r androidApp/build/outputs/apk/androidTest/debug/androidApp-debug-androidTest.apk
adb shell am instrument -w -e class 'org.cenanaec.android.CenaButtonsTest#captureButtonGallery' org.cenanaec.app.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/org.cenanaec.app/files/chu-25-buttons.png
```

The Android host pins Espresso 3.7.0 and AndroidX JUnit 1.3.0 alongside runner 1.7.0.
The older Espresso pulled transitively by Compose testing fails on the API 37 emulator
while looking up `InputManager.getInstance`. Espresso 3.7.0 replaces this reflective
lookup with `getSystemService`; see the [official release notes](https://developer.android.com/jetpack/androidx/releases/test#espresso-3.7.0).

Shared implementation is platform independent; Apple compilation and appearance
must also be checked on macOS.
