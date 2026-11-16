# Reusable cards and list items (CHU-27)

Visual source: [CENA/NAEC - Mobile App UI](https://www.figma.com/design/kRYj6Vwvf1PWp9oblWo56g/CENA-NAEC---Mobile-App-UI).
The source screens and component contexts were inspected before implementation.
Keep their differences: these are not interchangeable Material cards or uniform rows.
All components are in `org.cenanaec.ui.components` in commonMain and require `CenaTheme`.

| API | Source node | Baseline / observed distinction |
| --- | --- | --- |
| `CenaNextAssignmentCard` | `7:985` | Home: 361 × 340, dark #222, original calendar/location/confirmation artwork, white details action |
| `CenaUpcomingAssignmentRow` | `29:111` | Home: 361 × 96, 98dp date/time column, 18dp gaps, compact 14/10sp details |
| `CenaScheduleAssignmentRow` | `29:145`, `29:172`, `29:212` | Schedule: 393 × 140, centered 44dp calendar column, neutral Available/Pending/Unavailable selector |
| `CenaEventListItem` | `29:407`, `29:452` | Events: 393 × 104, 40dp left-aligned date column, Published text or Draft plus chevron |
| `CenaRosterLeaderListItem` | `29:231` | Roster: 393 × 70, 45dp portrait, Medium 15 name and Regular 13 role |
| `CenaRosterMemberListItem` | `29:245` | Roster: 393 × 54, 36dp portrait, no extra subtitle or action |
| `CenaTeamMemberRow` | `7:1516` | Management: 353 × 32, bold identity, independent role/menu controls |
| `CenaAssignmentSelectRow` | `7:1528` | Event editor: 361 × 30, actual Medium 15 screen override, 170 × 26 member picker |
| `CenaAssignmentSummaryRow` | `32:172`, `32:175` | Event Details: 393 × 31, actual Medium 14 position override, assigned/unassigned styles |
| `CenaRoleSummaryRow` | `29:566` | Roles: 393 × 60 including bottom border, role/count/chevron |
| `CenaSettingsNavigationRow` | `29:598` | Settings: 393 × 56, original 26dp icon slot, Medium 16 text, 16dp chevron |
| `CenaNotificationPreferenceRow` | `29:531` | Notifications: 393 × 64, source 11sp/17sp description, caller-owned 38 × 22 control slot |

Widths belong to the containing screen; rows generally fill the available constraints.
Heights are minimums. Text wraps and rows/cards can grow for localization and font
scaling instead of clipping it into a fixed 393px mockup. Screens own list scrolling,
section headers, gutters, spacing and any navigation or picker overlay.

`CenaListDivider` is separate from row heights. Its explicit Home, Schedule, Events
and Roles styles preserve the observed #EEE, #EBEBEB, #F3F4F6 and theme-divider grays.
The role-summary divider is included in that row; do not add it twice. No dividers
are automatically invented for roster rows.

## Data, actions and accessibility

Supply localized strings, including action descriptions, pluralized counts, status
labels and preformatted `CenaDateLabels`. Components do not read the clock, choose
time zones, fetch images, subscribe to repositories or start coroutines. Callers own
permission checks, asynchronous work, mutation state, selection and lifecycle.

The dark Home card has one details action; its whole surface is not another button.
Upcoming/Event/Role/Settings rows expose one caller-owned action. Schedule exposes
only its availability-selector callback. Team management has separate role and menu
callbacks, and the event-editor row exposes a member-picker callback. Disabled
management/selection controls suppress callbacks without claiming an approved
disabled visual state. No unshown dropdown contents or menus are created here.

Roster identities and Event Details assignment summaries are read-only. Portraits
are supplied as already-loaded `Painter` values; sample people are not embedded in
production components. Decorative images do not repeat adjacent accessible names.

Assignment summaries optionally show the original 16dp Available/Unavailable
indicators at the trailing edge (`54:158`, `54:162`). Supply a nonblank localized
status label; the component rejects an indicator with no assigned member or label.
No unknown/pending glyph, edit action, assignment blocking or confirmation behavior
is inferred from those colors. Null membership uses the supplied `unassignedLabel`.

`CenaEventPublication` changes only the observed publication styling. Screens must
filter draft events for members. Displaying a leader/role label does not grant
permission. Settings callers must omit leader-only entries for members.

Notification rows provide the source layout around a required control slot. The
source defines enabled-switch artwork only; the caller owns checked state, semantics,
interaction target and any approved off appearance. The gallery shows the original
enabled artwork as a layout reference, not a notification-delivery implementation.

## Original artwork

`figma-list-assets.json` records every runtime icon's Figma node, logical size,
3× PNG export and preserved SVG file. The PNGs are shared Compose resources, rendered
without tint at the source size. Distinct chevrons, pins and status colors remain
separate. Temporary Figma download URLs are not used at runtime.

The source roster portraits are downloaded into Android test assets only and supplied
through the same public painter API used by production callers. This keeps real
member imagery dynamic while reproducing the source examples in visual tests.

## Verification and galleries

```powershell
.\gradlew.bat checkCommonBoundaries :shared:jvmTest :shared:testAndroidHostTest :androidApp:assembleDebug :androidApp:assembleDebugAndroidTest :androidApp:lintDebug
.\gradlew.bat :androidApp:connectedDebugAndroidTest
```

`CenaListItemsTest` covers source baseline heights, isolated callbacks, disabled
controls, read-only availability semantics, unassigned copy, large-text growth and
five real-device galleries. Existing button and field tests remain regression checks.
The API 35 suite passes 23 tests: nine new card/list tests and fourteen existing
field/resource/button tests. Shared JVM and Android host tests each pass 70 tests;
Android builds and lint pass with no errors and the four existing warnings.
The galleries were compared with the live Figma references, including original asset
dimensions, management picker insets and the notification control at its 335dp x-position.

| Gallery | Android capture |
| --- | --- |
| Home card and upcoming row | [View](screenshots/chu-27-home.png) |
| Three Schedule states | [View](screenshots/chu-27-schedule.png) |
| Published and Draft events | [View](screenshots/chu-27-events.png) |
| Roster, management and assignment rows | [View](screenshots/chu-27-people.png) |
| Settings and notification layout | [View](screenshots/chu-27-settings.png) |

To retain gallery files before Gradle uninstalls the test APKs, install the built APKs
and run the explicit test classes directly:

```powershell
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
adb install -r androidApp/build/outputs/apk/androidTest/debug/androidApp-debug-androidTest.apk
adb shell am instrument -w -e class 'org.cenanaec.android.CenaListItemsTest' org.cenanaec.app.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/org.cenanaec.app/files/chu-27-home.png
```

Other gallery suffixes are `schedule`, `events`, `people` and `settings`. Galleries
exercise the reusable components; the application's launch placeholder is unchanged.
Apple compilation and iOS appearance/accessibility checks require macOS.
