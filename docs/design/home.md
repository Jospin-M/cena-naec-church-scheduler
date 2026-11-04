# Home

[CHU-32](https://linear.app/jospin-muhanuzi/issue/CHU-32/implement-home-screen)
implements the current [Home design](https://www.figma.com/design/kRYj6Vwvf1PWp9oblWo56g?node-id=1-18).
It uses the shared Home gutter, the original 178×46dp logo (`7:1487`, exported as
an unchanged 3× PNG), the greeting, the existing Next Assignment card and up to
two upcoming rows. The removed subtitle stays out. The existing navigation bar
retains its approved icon strokes and inactive gray.

The Home holder observes the active profile, team events, positions and the
member's assignments. It selects the earliest upcoming published assigned event,
then the next two distinct assigned events. It excludes declined slots, drafts,
past starts, other users and other teams. Accepted responses show the source
confirmation dot; pending responses use neutral copy. Dates are formatted in the
event's zone using the current English UI. The injected clock is read when the
repository emits and when Home is reopened or refreshed.

The app launches with a fake member and three fictional future assignments. The
app-only seed is anchored to its launch date; the deterministic repository test
fixtures are unchanged. Home uses shared loading, error and retained-data patterns.
Home opens immediately and observes data in place. A first read that lasts more
than 200 ms shows a small transparent ring. Refresh keeps the existing content
visible without an indicator. Errors use the existing retry button.

“View all” selects Schedule. “View Details” and upcoming rows open the guarded
Event Details route with the selected event and can return to Home. [My Schedule](schedule.md)
shows the member's assigned events. The remaining tabs and details route show a
heading until their product screens are implemented. The read holder closes when
Home leaves composition.

The Android tests exercise the app launch, both event entry points and the
Schedule link. Shared tests exercise filtering, ordering, deduplication, empty
data and repository updates.

![Home on Android](screenshots/chu-32-home.png)

iOS verification requires macOS and was not run.
