# Phase 6 secured mobile smoke test

Use a disposable SQL Server database and two Entra test accounts linked to separate roster entries on the same team. Give one account the leader role and seed at least one position. Keep a second team for scope checks. Use the secured HTTPS API and the existing mobile public-client registration. The Android emulator and iOS simulator must trust the API certificate. See the [mobile setup](../mobile/README.md#sign-in-to-the-secured-scheduling-api) and [permission matrix](phase-5-permissions.md).

## Scheduling workflow

1. Sign in as the leader, create an upcoming draft, and publish it. In a separate member session, open Schedule and verify that drafts are absent. Choose the new event under **Team events open for availability**. Set availability and verify it survives a refresh.
2. Refresh the leader's Event Details and find the member under **Team availability**. Edit the event, assign the member a position, and save.
3. Refresh the member's Schedule. The event moves to their assigned events. Open Event Details and verify that only their own slot is shown. Confirm the assignment. On a second event, decline the assignment and verify it leaves the upcoming assigned list.
4. Refresh leader Event Details and verify that both responses are visible. Query the test database for the event, availability, and assignment rows. Verify that the published target and owner match what the screens displayed.
5. Unpublish or cancel a published event through the leader routes. Refresh the member screen and verify the server removes it from the visible schedule. Verify a member with no access to the second team receives a denial from its secured scheduling routes.

## Outage and recovery

1. While signed in, load the member's Schedule and Event Details online. Disable connectivity. Leave and reopen the screens. Verify saved upcoming events and assignment details display a last-update time and disable writes.
2. Attempt an availability or assignment response after losing the network while a previously online screen is still open. Verify the failed submission does not change the confirmed choice. Restore connectivity, tap Retry or Refresh, and submit again.
3. Restart the app, reauthenticate online with the same account, and make the scheduling endpoints temporarily unavailable. Verify the previous snapshot survives process restart. Sign out, sign in as the other account, and check that the original account's cache is unavailable.
4. Exercise 401, 403, 404, validation failure, stale write conflict, timeout and server failure. A revoked session returns to sign-in, inaccessible records disappear, and the failure messages identify the relevant action. When an event create times out, check the refreshed schedule before retrying.

## Verification record

Record the branch commit, platform and OS, anonymized fixture names, steps passed, and observed failures. Include server status and timing where available. Keep authorization headers, account credentials, and invitation secrets out of the record.

Run the automated checks in the [mobile verification guide](../mobile/README.md#verification-and-formatting) and [backend verification guide](../README.md#build-and-test). The Room and mock HTTP tests run without a live tenant. The Development API integration test uses the seeded unauthenticated route set. Use this runbook to verify the real secured mobile workflow on each platform.
