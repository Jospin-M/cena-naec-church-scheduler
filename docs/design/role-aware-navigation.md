# Role-aware navigation

[CHU-29](https://linear.app/jospin-muhanuzi/issue/CHU-29/implement-role-aware-navigation)
adds fake-session policy, guarded typed routes and a shared Compose host. It follows
the approved role and interaction notes in the Figma Developer Handoff (`36:114`,
`36:138`) and Navigation & Flows. [Home](home.md) is wired at launch; the other
product screens are tracked separately. No application
role-picker screen is added: Figma explicitly labels its launcher as review controls.

## Approved role behavior

| Capability | Member | Leader in active team |
| --- | --- | --- |
| Home, Schedule, Events, Team, Settings tabs | All five | All five |
| Event list/details | Published events only | Published and draft events |
| Event information, assignments and notes | Read-only details | Details and management controls |
| New, Edit, Publish, Unpublish, Delete event | Hidden and rejected | Available at approved source routes |
| Account, calendars, notifications, language, support | Available | Available |
| Manage Team and team roles | Hidden and rejected | Settings → Manage Team → Roles |

Event Details — Member (`32:152`) omits management controls. Leader Event Details
(`1:26`) retains them. Settings — Member (`32:290`) omits Manage Team. Assignment
rows open Event Details; the removed Assignment Details route is not recreated.
Navigation retains the user's icon/stroke and neutral inactive-gray corrections
documented in [bottom navigation](bottom-navigation.md).

## Ownership and integration

`FakeNavigationSession(userId, teamId, role)` is an explicit local fixture context.
It does not authenticate a user, edit membership records, persist credentials, or
replace server authorization. Leadership never grants access to another team's
events. The default role is member, and blank IDs are rejected.

`CenaNavigationState` belongs to the UI thread. Create it with
`rememberCenaNavigationState(session)` or retain an explicit owner. All five tabs
have independent stacks. Selecting the active tab changes nothing. Event details
can open from Home, Schedule or Events, and `back()` returns to that origin.
`cancelEdit()` pops an editor without saving and the host evicts its local state.
Mutation/save results and validation remain owned by the screen/repository.

Use `visibleEvents(repositorySnapshot)` for role-filtered lists, `openEvent(event)`
for guarded details, `open(CenaLeaderAction)` for create/edit/team routes, and
`openSettings(CenaSettingsDestination)` for shared preferences. Rejected requests
return false and leave state unchanged. Publication/deletion are callbacks, not
invented destinations or automatic repository mutations.

Wrap leader-only source components in `CenaLeaderControl`. It hides unavailable
controls and supplies a click callback that calls `perform` against the **current**
session and originating entry. A retained callback cannot grant permission after a downgrade
or activate against a different event entry. Direct route methods enforce the same policy, so visibility is
not the only guard. Screens still own asynchronous work, lifecycle and errors;
callback exceptions propagate rather than being swallowed.

`CenaNavigationHost` composes the current typed entry using a caller-supplied screen
slot. The `App(dependencies, navigation, labels, content)` overload installs this
host inside the existing dependency provider and theme. The five tabs appear at
roots; nested source screens omit the bar. The bar reserves bottom safe space at
roots, and the host marks it consumed for the screen body. Use the shared
[screen shells](screen-layout.md) for the remaining safe areas. On Android, system
Back pops Event Details from its originating tab through the same stack as the
on-screen Back button. At tab roots, Android handles Back normally. The member
flow test covers Home, Schedule, Team, and restoration of the selected Schedule
filter after tab switches. [CHU-36](https://linear.app/jospin-muhanuzi/issue/CHU-36/implement-member-navigation-flow)

Use `rememberSaveable` (or `rememberScrollState`) inside screen slots. The host
keeps separate state per entry across tab switches and nested routes, removes
popped entries, and clears old user/team/role state on session replacement.
Screen-owned repository holders must use their own lifecycle scopes, not a
composition-global coroutine. Navigation is in memory; process-death restoration,
authentication and complete product flows are not claimed by this foundation.
Screens should resolve current repository data by the event ID before mutations;
route event snapshots are local navigation data, not live authorization records.

## Verification

Run with JDK 21:

```powershell
.\gradlew.bat checkCommonBoundaries :shared:jvmTest :shared:testAndroidHostTest :androidApp:assembleDebug :androidApp:assembleDebugAndroidTest :androidApp:lintDebug
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
adb install -r androidApp/build/outputs/apk/androidTest/debug/androidApp-debug-androidTest.apk
adb shell am instrument -w -e class 'org.cenanaec.android.CenaNavigationStateTest,org.cenanaec.android.CenaNavigationHostTest,org.cenanaec.android.CenaBottomNavigationTest' org.cenanaec.app.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/org.cenanaec.app/files/chu-29-role-navigation.png docs/design/screenshots/chu-29-role-navigation.png
```

Shared policy tests cover member publication visibility, team-scoped leadership,
and invalid identities. Eight navigation tests cover tab retention, source routes,
all leader guards, direct draft/foreign-team attempts, Back origins, cancellation,
settings, identity/team changes and stale callbacks. Six Compose integration tests
cover entry-local retention, cancelled forms, role-change eviction/visibility, and
published-only versus draft-inclusive composition, including callback isolation between event entries
and revocation through the remembered owner when the supplied fake context changes.

The screenshot is a **host integration fixture**, using the existing source event
rows and navigation bar. It is not a completed Member Events or Leader Events
screen; those are separate product issues.

![Member and leader host fixtures](screenshots/chu-29-role-navigation.png)

Apple compilation and simulator verification require macOS and were not run here.
