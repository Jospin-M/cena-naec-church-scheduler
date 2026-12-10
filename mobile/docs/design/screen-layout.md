# Screen layout conventions

CHU-30 provides shared Compose screen shells and app bars.
Use these components in product screens such as [Home](home.md).

Use `CenaScreen` for forms and short content. Use `CenaLazyScreen` for long lists and
give items stable keys. Each shell provides a single vertical scroller between optional
fixed `topBar` and `footer` slots. Put inline actions in the body when they should scroll
with content. Screen slots own spacing between sections and action callbacks. Avoid
nesting vertical scrollers or putting fixed bars inside the scrolling body.

Body padding is applied once, inside the scroller. Both shells default to edge-to-edge
so full-width rows and dividers can use their own internal padding.

| Body | Padding | Screen examples |
| --- | --- | --- |
| Home | 16dp sides, 6dp top | Home |
| Edge-to-edge | None; rows supply their own | Events and Settings |
| Event details | 20dp sides when children do not already apply it | Event Details |
| Event editor | 16dp sides, 10dp top, 20dp bottom | Create/Edit Event |
| Authentication | 24dp sides | Authentication |

Use explicit `PaddingValues` when a screen has different measurements. Keep the
Home logo in the Home body and omit a generic header from Settings. App bar sizes
are minimums: titles and actions can wrap and grow for larger text.

| App bar | Baseline | Screen example |
| --- | --- | --- |
| Back, with optional Edit | 52dp, 16dp sides; title in body | Event Details |
| Back with Account title | 48dp, 16dp sides | Account Settings |
| Back with preference title | 56dp, 16dp sides | Language |
| Editor Cancel / title / Save | 52dp plus 1dp divider, 16dp sides | Create/Edit |
| Events trailing action slot | 62dp, 16dp sides | Events |

The bundled back icons are `chu30_back_detail` (10×18dp, also used in Account)
and `chu30_back_preferences` (10×17dp). Labels, Back and Save behavior, and role-based Edit
visibility are supplied by callers. Use the existing role guard for leader actions.

The shells consume safe drawing insets, including the keyboard, so pinned actions
stay above it. At a navigation root, the bottom bar reserves the bottom inset and
the host marks it consumed for the body. Nested screens reserve their own bottom
inset. Custom insets can be passed for previews and tests. The default scroll states
are saveable inside the navigation host, so returning to a tab restores its position.

Android verification covers source bar sizes and actions, narrow layouts with
large translated text, fixed bars during form scrolling, lazy position restoration,
and avoiding duplicate bottom padding. With the debug and test APKs installed, run:

```powershell
adb shell am instrument -w -e class org.cenanaec.android.CenaScreenLayoutTest org.cenanaec.app.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/org.cenanaec.app/files/chu-30-app-bars.png docs/design/screenshots/chu-30-app-bars.png
```

The gallery shows shared components in isolation, rather than complete screens.

![Shared app bar variants](screenshots/chu-30-app-bars.png)

Apple compilation and simulator verification require macOS.
