# Bottom navigation

CHU-28 implements the reusable shared `CenaBottomNavigation` component from
[CENA/NAEC - Mobile App UI](https://www.figma.com/design/kRYj6Vwvf1PWp9oblWo56g),
Design System page. The app combines the source Schedule and Events tabs into one
Schedule destination. Members and leaders share Home, Schedule, Team and Settings.
Schedule shows personal assignments for members and team events for leaders. Role permissions
belong to destination screens; the [CHU-29 navigation foundation](role-aware-navigation.md)
provides guarded routes and role-aware actions for their integration.

## Layout and color

The bar uses the Settings reference's 73dp baseline and 11sp Inter labels across all tabs.
Every inactive icon and label uses the reference's neutral dark gray `#4A4A4A`.
Per the user's stroke reference, all states use the Settings variant's Home,
Schedule, Team and Settings artwork at 22dp with 1.5dp strokes. Selection changes color
without changing any icon's shape, size or stroke weight.

| Selected tab | Figma node | Selected color |
| --- | --- | --- |
| Home | `7:1371` | `#FF1919` |
| Schedule | `7:1393` | `#E5190A` |
| Team | `7:1415` | `#E53935` |
| Settings | `7:1460` | `#FF0000` |

All use regular labels, a white surface, and the same top divider. Icons use the
same inactive and selected colors as their labels.
The 23 original SVGs and their 3x PNG exports
are retained in [the asset manifest](figma-navigation-assets.json) for provenance;
the differing per-state icon assets are superseded by these corrections.

Source column proportions and spacing scale with available width. Icons are 22dp.
Pointer activation is limited to each icon's 22dp bounds. Labels and surrounding
space do not select a tab. The complete tab keeps its accessible name, selected
state, accessibility action and keyboard focus.
Labels can wrap and increase the bar height for larger fonts or translations.

## Ownership and integration

Use this component inside `CenaTheme`, normally in a Scaffold's bottom-bar slot.
Supply a `CenaDestination`, `CenaNavigationLabels` translated by the caller, and an
`onDestinationSelected` callback. All four destinations remain available to both roles.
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

The eight Android tests cover all four visual variants, typed selection and
reselection, external state changes, translation, keyboard activation, explicit and
ancestor-consumed insets, and large localized labels at 320dp with 2x font scaling.
The gallery below renders the real shared component at source width (393dp) in
Home, Schedule, Team, Settings order, without system insets.

![Five native navigation variants](screenshots/chu-28-navigation.png)

Apple compilation and simulator verification require macOS and remain unverified here.
