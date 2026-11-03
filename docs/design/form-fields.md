# Reusable form fields (CHU-26)

![Android gallery of reusable form-field variants](screenshots/chu-26-form-fields.png)

Use `CenaTextField` and `CenaPasswordField` from `org.cenanaec.ui.components` under
`CenaTheme`. Both live in commonMain and use Compose Foundation editing with the
existing Inter styles, auth outline, white surface, source corner radius and minimum
field heights. Icons are optional composition slots; there is no Android drawable or
platform API in the shared components. Width follows the parent; constrain it with
the outer modifier. Minimum heights grow with multiline text, hints and font scaling.

```kotlin
CenaTextField(
    value = email,
    onValueChange = onEmailChange,
    label = "Email",
    placeholder = "name@example.com",
    errorText = emailError,
    keyboardOptions = KeyboardOptions(
        keyboardType = KeyboardType.Email,
        imeAction = ImeAction.Next,
    ),
)
CenaPasswordField(
    value = password,
    onValueChange = onPasswordChange,
    label = "Password",
    passwordVisible = passwordVisible,
    onPasswordVisibilityChange = onPasswordVisibilityChange,
    showPasswordLabel = "Show password",
    hidePasswordLabel = "Hide password",
)
```

All displayed strings, including reveal/hide action names, come from callers for
localization. Keep value updates synchronous with edits to preserve IME behavior.
Fields never trim text, enforce validation rules, submit a form or start a coroutine.
Callers own values, validation timing, persistence, busy state and lifecycle. Initialize
password visibility to false and reset it when leaving the form. Masking is visual
presentation, not encryption or secure storage; never log or persist passwords in UI
state snapshots. Password keyboard type and disabled autocorrection are retained while
revealed. Toggle state changes do not modify the password. Read-only fields retain
focus/selection and password reveal; disabled fields also disable reveal and reject focus.

## Validation and focus

A nonblank `errorText` sets error semantics on the editable node and replaces helper
text below it. Clearing or blanking the error restores helper text. Supporting messages
use a polite live region. The label remains visible above the input and names the input
for accessibility; placeholder/icon decoration does not replace that name. Decorative
icon slots should omit redundant content descriptions. Callers must disable any custom
interactive trailing content when the field is disabled.

Fields do not request focus on composition or validation changes. Standard
`Modifier.focusRequester(...)` and `Modifier.focusProperties(...)` can be applied to
the outer subtree. Configure `KeyboardOptions` for email, phone, Next or Done as needed.
Compose's default IME behavior moves focus on Next and dismisses the keyboard on Done;
provide `KeyboardActions` to submit, clear focus or override traversal. Form owners
should request focus in response to a user action or an appropriate lifecycle effect.
Use `singleLine = false` for notes; line breaks are preserved and height is unconstrained.

## Design defaults

The handoff leaves validation, focus, disabled and reveal-state visuals unresolved.
This implementation uses a 2dp focused outline with Settings action red, the existing
1dp auth outline at rest, and Material's compatibility error color for validation.
Disabled text uses 38% input color and the outline uses 12% black. Text errors remain
visible, so validation is conveyed by wording and semantics as well as color. The
common Compose eye/cross drawing is a default, not a source-matched approved icon.
These treatments require design review and do not add universal error tokens to CenaColors.

## Verification

Run with JDK 21 and a running Android device/emulator:

```powershell
.\gradlew.bat checkCommonBoundaries :shared:jvmTest :shared:testAndroidHostTest :androidApp:assembleDebug :androidApp:lintDebug :androidApp:connectedDebugAndroidTest
```

`CenaTextFieldsTest` covers caller-owned editing/replacement, error/helper semantics,
focus requests and Next/Done behavior, disabled/read-only editing, password visibility,
large multiline text and a gallery capture. Tests are in the Android host while the
components remain shared. Apple compilation, keyboard and accessibility verification
require macOS/iOS and remain separate checks.

The full 11-test UI suite (seven form-field tests and four button regression tests)
passed on an isolated API 35 emulator. The API 37 preview emulator encountered app
startup timeouts during the final rerun, so complete preview-device verification
remains outstanding. The screenshot above was captured and reviewed on API 35.

Gradle may uninstall test APKs and remove screenshots after the run. Capture the
gallery directly using the built APKs:

```powershell
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
adb install -r androidApp/build/outputs/apk/androidTest/debug/androidApp-debug-androidTest.apk
adb shell am instrument -w -e class 'org.cenanaec.android.CenaTextFieldsTest#captureFormFieldGallery' org.cenanaec.app.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/org.cenanaec.app/files/chu-26-form-fields.png
```

The gallery is test-only; the launch placeholder remains unchanged. These reusable
inputs do not normalize every screen-specific field height or implement dropdowns,
date pickers or form submission flows.
