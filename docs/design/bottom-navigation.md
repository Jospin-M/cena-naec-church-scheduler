# Bottom navigation

CHU-28 implements the reusable shared `CenaBottomNavigation` component from
[CENA/NAEC - Mobile App UI](https://www.figma.com/design/kRYj6Vwvf1PWp9oblWo56g),
Design System page. The source and its Developer Handoff specify the same five tabs
for members and leaders: Home, Schedule, Events, Team, Settings. Role permissions
belong to destination screens; the [CHU-29 navigation foundation](role-aware-navigation.md)
provides guarded routes and role-aware actions for their integration.

## Source variants

The selected destination chooses the observed selected label color and bar layout.
Every inactive icon and label uses the reference's neutral dark gray `#4A4A4A`.
Per the user's stroke reference, all states use the Settings variant's Home,
Schedule, Team and Settings artwork at 22dp with 1.5dp strokes. The approved dotted
Events calendar stays 24dp with its original 2dp stroke. Selection changes color
without changing any icon's shape, size or stroke weight.

| Selected tab | Figma node | Baseline height | Labels | Selected / inactive label color |
| --- | --- | --- | --- | --- |
| Home | `7:1371` | 68dp | 12sp | `#FF1919` / `#4A4A4A` |
| Schedule | `7:1393` | 68dp | 12sp | `#E5190A` / `#4A4A4A` |
| Events | `7:1437` | 82dp | 11sp | `#E8192C` / `#4A4A4A` |
| Team | `7:1415` | 68dp | 12sp | `#E53935` / `#4A4A4A` |
| Settings | `7:1460` | 73dp | 11sp | `#FF0000` / `#4A4A4A` |

All use bundled Inter, semibold selected labels, regular inactive labels, a white
surface, and the source-specific one-pixel top divider. Icons use the same
inactive/selected colors as their labels. Events always uses `chu28_home_events`.
The 23 original SVGs and their 3x PNG exports
are retained in [the asset manifest](figma-navigation-assets.json) for provenance;
the differing per-state icon assets are superseded by these corrections.

Source column proportions and spacing scale with available width. Icons are 22dp,
except Events, which stays 24dp in every state (within the selected
Events icon's original 32x28dp container).
Tab targets are at least 48dp tall while preserving the visible source alignment.
Labels can wrap and increase the bar height for larger fonts or translations.

## Ownership and integration

Use this component inside `CenaTheme`, normally in a Scaffold's bottom-bar slot.
Supply a `CenaDestination`, `CenaNavigationLabels` translated by the caller, and an
`onDestinationSelected` callback. All five destinations always remain available.
The callback emits the stable typed identity only for a different destination;
active-tab reselection does nothing. Rendering externally changed selection emits
no callback. No router, authentication state, or coroutine scope is created here.

The application router owns the selected tab, per-tab stacks and scroll restoration,
and permissions inside screens. CHU-28 adds a shared component without inventing
placeholder destination screens. CHU-29 provides the shared host and guarded route APIs;
the product-screen issues supply the completed screens.

The default consumes safe drawing horizontal and bottom insets outside the source
baseline. Compose's inset consumption avoids adding ancestor-consumed insets twice.
Pass `WindowInsets(0)` for source-sized previews or when the host handles safe areas.
Tabs expose localized names, `Role.Tab`, selection and standard focus/keyboard actions.

## Verification

With JDK 21, run:

```powershell
.\gradlew.bat checkCommonBoundaries :shared:jvmTest :shared:testAndroidHostTest :androidApp:assembleDebug :androidApp:assembleDebugAndroidTest :androidApp:lintDebug
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
adb install -r androidApp/build/outputs/apk/androidTest/debug/androidApp-debug-androidTest.apk
adb shell am instrument -w -e class org.cenanaec.android.CenaBottomNavigationTest org.cenanaec.app.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/org.cenanaec.app/files/chu-28-navigation.png docs/design/screenshots/chu-28-navigation.png
```

The eight Android tests cover all five visual variants, typed selection and
reselection, external state changes, translation, keyboard activation, explicit and
ancestor-consumed insets, and large localized labels at 320dp with 2x font scaling.
The gallery below renders the real shared component at source width (393dp) in
Home, Schedule, Events, Team, Settings order, without system insets.

![Five native navigation variants](screenshots/chu-28-navigation.png)

Apple compilation and simulator verification require macOS and remain unverified here.
