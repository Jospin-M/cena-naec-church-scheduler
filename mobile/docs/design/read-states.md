# Shared read states

[CHU-31](https://linear.app/jospin-muhanuzi/issue/CHU-31/implement-shared-ui-state-patterns)
connects the existing `UiState` from repository state holders to Compose screen slots.
The [Figma handoff](https://www.figma.com/design/kRYj6Vwvf1PWp9oblWo56g?node-id=36-138)
does not specify loading, empty or error visuals. Screens supply their own localized
messages and actions; normal content continues to use the existing Figma components.

| Read snapshot | Slot | Behavior |
| --- | --- | --- |
| No success, reading | Loading | Show initial progress without claiming the list is empty |
| No success, failed | Error | Show a localized error; offer retry when applicable |
| Successful empty result | Empty | Keep the successful result and its refresh status |
| Successful content | Content | Keep data visible through refresh and read failure |

Classify a holder snapshot with `state.toReadPresentation()`. For a list, pass the
screen's emptiness predicate, for example `state.toReadPresentation(List<Event>::isEmpty)`.
Apply any role or tab filters to the snapshot before classifying and rendering it.
Forms and other screens with no empty case can omit the predicate. The predicate
is only evaluated after a successful snapshot exists. A missing snapshot with
neither an active read nor an error is treated as an unexpected failure.

Pass the result to `CenaReadContent`, supplying `loading`, `error`, `content` and,
when applicable, `empty` slots. The renderer adds no layout or scrolling. Use the
[screen shells](screen-layout.md) for bars and body scrolling and keep those bars
outside the state switch when they should remain visible across states.

The content and empty slots receive `SnapshotStatus.Current`, `Refreshing` or
`Failed(error)`. Handle these as nonblocking status updates inside the same slot;
do not key the slot by its status. A refresh or read error keeps the last successful
snapshot visible, including an empty one, and preserves the active slot's local
Compose state. A successful response can still change the active slot.

Apply `Modifier.cenaReadStatus()` to status text for polite accessibility updates.
Use `loading = true` for indeterminate progress semantics. Screen code owns the
localized error mapping and retry action, which can call the holder's `refresh()`.
The renderer never retries automatically, starts coroutines, or exposes exceptions.
`MutationState` remains independent: a failed Save should not replace read content.

The Android gallery is a fixture showing all four slots. Its status copy and
retry placement are examples; only the normal event row is an approved visual.

![Read state integration fixtures](screenshots/chu-31-read-states.png)

Shared tests cover classification and preservation of typed failures and data.
Android tests cover slot transitions, caller-owned retry, accessibility semantics,
and retained local state. With debug and test APKs installed, run:

```powershell
adb shell am instrument -w -e class org.cenanaec.android.CenaReadContentTest org.cenanaec.app.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/org.cenanaec.app/files/chu-31-read-states.png docs/design/screenshots/chu-31-read-states.png
```

Apple compilation and simulator verification require macOS.
