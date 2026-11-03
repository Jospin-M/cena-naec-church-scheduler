# Shared UI state holders (CHU-21)

`org.cenanaec.shared.state` provides platform-independent state holders over the
CHU-19 repository interfaces. They have no Compose, Android SDK, Apple framework,
navigation, or dependency-container dependencies. CHU-21 specifies no per-screen
schema; this first implementation supplies scoped domain collections and profile
state for later screens, not fully joined screen presentation models.

| Holder | Read scope | Actions |
| --- | --- | --- |
| `ProfileStateHolder` | One user's profile | Save that profile |
| `TeamsStateHolder` | One user's teams | Read only |
| `RosterStateHolder` | One team's memberships | Save/remove membership |
| `EventsStateHolder` | One team's events | Save, publish, remove event |
| `PositionsStateHolder` | One team's positions | Save/remove position |
| `AvailabilityStateHolder` | One user within one team | Save/remove declaration |
| `AssignmentsStateHolder` | One event's slots | Save/remove assignment |
| `MyAssignmentsStateHolder` | One user's assignments across teams | Accept/decline via respond |

## Reading state

Each holder exposes read-only `StateFlow<UiState<T>>`:

- Initially `isLoading` is true, with null data and no error.
- Successful snapshots replace data and clear loading/error. An empty list is
  successful content, not a missing-data or loading state.
- Expected repository failures set `UiError.Repository(code)` and end loading,
  preserving any previous successful data. Later success clears the error without
  resubscribing when the repository recovers.
- Unexpected `Exception`s become `UiError.Unexpected`, without raw exception details
  or localized text in the UI state. Cancellation propagates without an error state.
  A stream completing without a first snapshot is treated as unexpected failure.
- `refresh()` cancels the previous observation and re-subscribes. It retains data,
  clears the error, and sets loading until the next result. It is also the retry action
  for a stream that threw. Old observation generations cannot update the new state.

## Writes

Actions return a coroutine `Job`, or null when closed/cancelled or another action is
still running. Writes are not queued or automatically retried. `mutation` exposes
`Idle`, `Running`, `Succeeded`, or `Failed(UiError)` independently from read state.
`clearMutation()` acknowledges a completed result; it cannot dismiss a running action.
Cancelling a returned job resets its running indicator without showing an error.

Writes always use repository methods and never edit the read snapshot optimistically.
Observers receive actual stored values. Expected write errors preserve displayed data;
unexpected exceptions become a mutation error without cancelling observation.

Actions reject a mismatched bound profile/team/user/event with `INVALID_INPUT`.
Actions targeting an existing list item (delete, publish, or respond) also require it
to be present in the holder's current data. Saving new valid items does not require an
existing list entry. Repositories still validate current references and conflicts:
UI scope guards are not authorization or concurrency guarantees.

## Ownership and usage

```kotlin
val holder = MyAssignmentsStateHolder(memberId, assignmentRepository, screenScope)

// Collect holder.state and holder.mutation in the UI lifecycle.
holder.respond(assignmentId, AssignmentResponse.ACCEPTED)
holder.refresh() // Explicit retry or refresh.
holder.close()   // When the screen is disposed.
```

Pass a lifecycle-bound `CoroutineScope` with a Job and an appropriate UI dispatcher.
The holder creates a supervised child job and uses the supplied dispatcher; it never
assumes Android's main dispatcher or uses GlobalScope. Cancelling the parent cancels
all holder work. `close()` is safe to repeat and cancels only the holder's child scope,
including observations and mutations. Later refresh/actions are rejected.

Construct, refresh, and close a holder on its owning UI dispatcher. Create a new
holder when its bound IDs change and close the old one. There is no dynamic global
selected user/team. Refresh does not cancel a write already in progress. As with the
repositories, cancellation does not undo a write already committed before cancellation.

Member visibility filtering, joins between assignments/events/profiles, localized
messages, screen-specific sorting, form validation, real authorization, and navigation
remain outside these foundation holders. Event lists include drafts and assignment
lists include pending/declined items; the future member UI must apply its display policy.

Common tests use the deterministic CHU-20 repositories and controlled coroutine flows
to verify loading, empty content, recovery, errors, duplicate actions, lifecycle and
cancellation, scope guards, and propagation across independent holders. Run:

```powershell
.\gradlew.bat checkCommonBoundaries :shared:jvmTest :shared:testAndroidHostTest
```

Apple execution still requires macOS. This issue adds no visible screen changes.
