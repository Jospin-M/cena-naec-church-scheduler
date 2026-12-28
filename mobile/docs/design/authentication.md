# Authentication screen verification

The shared Compose UI follows the Sign In, Sign Up, and Forgot Password frames on the CENA NAEC Authentication page in Figma. Android uses its own status bar. The recovery screen offers an email code because that is what Entra External ID sends. The verification and new-password screens continue the flow using the same form components.

| Verification | Result |
| --- | --- |
| Android UI instrumentation on the Medium_Phone emulator, API 37 | 7 passed. Covered email/password validation and clearing, Google action dispatch, sign-up details, recovery navigation and email carryover, password confirmation, busy-state controls, and captures of all three reference screens. |
| Shared JVM suite | 96 passed, 1 skipped. Includes three account-flow tests using Entra response fixtures. |
| Shared Android host suite | 95 passed. Includes the same three account-flow tests. |
| Android debug build and lint | Passed. |

The three Android renders were compared with the Figma frames. The account-flow tests use simulated provider responses. Live account creation, live password recovery, and iOS runtime rendering were outside this verification run. The existing `checkCommonBoundaries` check still reports the dependency from `AuthenticatedScheduling.kt` to `ClientDependencies`.

From `mobile/` in PowerShell with an Android emulator connected:

```powershell
.\gradlew.bat :shared:jvmTest :shared:testAndroidHostTest :androidApp:assembleDebug :androidApp:lintDebug
.\gradlew.bat :androidApp:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=org.cenanaec.android.AuthenticationFormTest'
```

The instrumented capture test writes `auth-sign-in.png`, `auth-sign-up.png`, and `auth-recovery.png` to the app under test's external files directory. The account-flow and UI commits are `94a863b` and `b5fae09`.
