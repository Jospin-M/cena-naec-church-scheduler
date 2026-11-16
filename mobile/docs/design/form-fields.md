# Reusable form fields (CHU-26)

Visual source: [CENA/NAEC - Mobile App UI / Authentication](https://www.figma.com/design/kRYj6Vwvf1PWp9oblWo56g/CENA-NAEC---Mobile-App-UI?node-id=0-1).
Inspect that live page before changing these components. The shared theme supports
the source; a generic Material field is not a substitute for its observed appearance.

![Authentication Sign In input pair rendered on Android](screenshots/chu-26-auth-fields.png)

![Android gallery of reusable form-field variants](screenshots/chu-26-form-fields.png)

Use `CenaTextField` and `CenaPasswordField` from `org.cenanaec.ui.components` under
`CenaTheme`. Both live in commonMain and use Compose Foundation editing with the
existing Inter styles, auth outline, white surface, source corner radius and minimum
field heights. Icons are optional composition slots; there is no Android drawable or
platform API in the shared components. Width follows the parent; constrain it with
the outer modifier. There is no caption above the field: the accessible `label` is
also its in-field hint while empty. A non-null `placeholder` overrides that hint.
Minimum heights grow with multiline text, hints and font scaling.

Measured source mapping (read 3 November 2026):

| Source instance | Baseline and content |
| --- | --- |
| Sign In plain input `1:337` | 345 × 48; 12dp horizontal padding; 5dp radius; 1dp auth outline |
| Sign Up first name `7:835` | Same input, 167.5 × 48 in its two-column row |
| Password `29:30` | 345 × 48; text at (12,16); original 22 × 22 eye at (311,13) |
| Forgot Password email `7:839` | 345 × 50; text at (12,17); use `minHeight = CenaTheme.dimensions.resetFieldHeight` |

Hint and entered text both use Inter Regular 13 and `CenaTheme.colors.inputText`
(source RGB 0.12/0.13/0.17). The 48dp password field does not use the unrelated
52.969566dp auth-icon measurement. The Sign In pair has a 14dp vertical gap.

The original eye SVG is preserved in `assets/auth_password_eye.svg`; its unmodified
Figma node `I29:30;29:27` is also exported at 3× into the shared drawable resource
`auth_password_eye.png` (66 × 66 pixels), rendered at exactly 22dp without tinting.
The source eye is used in both visibility states; no invented crossed-eye drawing
is substituted. The reveal/hide action name changes for accessibility. A 48dp
interactive target is centered over the 22dp visual slot without widening the field
or moving the icon away from its source 12dp right inset.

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
use a polite live region. The accessible name remains attached to the input after
the in-field hint disappears on entry. Decorative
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

The source leaves validation, focus and disabled visuals unresolved.
This implementation thickens the same auth outline to 2dp on focus, retains the
source 1dp outline at rest, and uses Material's compatibility error color for validation.
Disabled text uses 38% input color and the outline uses 12% black. Text errors remain
visible, so validation is conveyed by wording and semantics as well as color.
These unobserved interaction treatments still require design review and do not add
universal error tokens to CenaColors. The resting Authentication fields and eye
asset follow the observed design directly.

## Android resource packaging

The KMP Android target explicitly enables `androidResources`. Without this AGP 9
setting, the APK omitted all shared Compose assets, including the bundled Inter
fonts and the eye image. This correction enables real theme font and image loading;
it does not replace missing assets with system fonts or a hand-drawn substitute.
An Android test opens all four font faces and the eye from the packaged assets and
checks that they are nonempty. See the [Compose resource setup guidance](https://kotlinlang.org/docs/multiplatform/compose-multiplatform-resources-setup.html).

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

Source-geometry tests additionally verify that both Authentication fields stay 48dp
tall and that their pair occupies 110dp including the 14dp gap, with no extra caption.
All 14 UI tests passed on API 35: ten field/resource tests and four button regression
tests. The corrected captures above use the packaged Inter fonts and original eye;
both were visually checked against the Authentication source.
Apple and API 37 preview-device verification remain separate checks.

Gradle may uninstall test APKs and remove screenshots after the run. Capture the
gallery directly using the built APKs:

```powershell
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
adb install -r androidApp/build/outputs/apk/androidTest/debug/androidApp-debug-androidTest.apk
adb shell am instrument -w -e class 'org.cenanaec.android.CenaTextFieldsTest#captureFormFieldGallery' org.cenanaec.app.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/org.cenanaec.app/files/chu-26-form-fields.png
adb shell am instrument -w -e class 'org.cenanaec.android.CenaTextFieldsTest#captureAuthenticationFieldReference' org.cenanaec.app.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/org.cenanaec.app/files/chu-26-auth-fields.png
```

The gallery is test-only; the launch placeholder remains unchanged. These reusable
inputs do not normalize every screen-specific field height or implement dropdowns,
date pickers or form submission flows.
