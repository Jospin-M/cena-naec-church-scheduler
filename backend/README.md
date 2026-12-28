# Scheduling API

The .NET 10 backend stores teams, members, events, positions, availability, and assignments in SQL Server. The [Kotlin Multiplatform client](../mobile/README.md) can connect to the local API or use its demo repositories. Scheduling routes accept caller-supplied development identities. Run the API locally with fictional data.

## Run locally

Install the .NET 10 SDK and start a SQL Server 2022 or later Database Engine. From the repository root in PowerShell, set the connection string and apply migrations:

```powershell
$env:ConnectionStrings__Scheduling = 'Server=.;Database=cena_scheduling;Integrated Security=True;Encrypt=True;TrustServerCertificate=True'
dotnet run --project backend/ChurchScheduler.Api/ChurchScheduler.Api --no-launch-profile -- --migrate
```

Use a running SQL Server 2022 or later Database Engine. The example uses Windows Authentication on the local default instance and trusts its development certificate. For a named instance, substitute its name in both the connection string and SSMS. The migration identity needs permission to create the database and schema. If it lacks database creation permission, have an administrator create the empty database first.

### Inspect the database in SSMS 22

1. Open SSMS and connect Object Explorer to **Database Engine**. Use **.** as the server name for the local default instance and **Windows Authentication**.
2. Under **Connection Security**, keep **Mandatory** encryption. For a local self-signed development certificate, enable **Trust server certificate**. For a remote server, use its trusted certificate.
3. After running the migration or seed command, refresh **Databases**, expand **cena_scheduling → Tables**, and open **New Query**. Select `cena_scheduling` in the database dropdown and run:

```sql
SELECT DB_NAME() AS current_database;
SELECT [MigrationId] FROM dbo.__EFMigrationsHistory;
SELECT [Id], [Title], [Status], [StartsAt] FROM dbo.events ORDER BY [StartsAt], [Id];
```

[Microsoft SSMS connection guide](https://learn.microsoft.com/en-us/ssms/quickstarts/ssms-connect)

To populate a development database with fictional teams and scheduling scenarios, run:

```powershell
$env:ASPNETCORE_ENVIRONMENT = 'Development'
dotnet run --project backend/ChurchScheduler.Api/ChurchScheduler.Api --no-launch-profile -- --seed
```

The seed reuses the mobile demo's Worship team, Alex, Sam, Sunday services, Vocalist position, and filled and unfilled slots. It adds a second team, a draft rehearsal, and examples of each assignment response. The first run places services in upcoming weeks in Edmonton. Reruns preserve existing rows and dates.

Start the API in the same shell:

```powershell
dotnet dev-certs https --trust
dotnet run --project backend/ChurchScheduler.Api/ChurchScheduler.Api --launch-profile https
```

The HTTPS profile listens on `https://localhost:7264`. Use the bundled [HTTP requests](ChurchScheduler.Api/ChurchScheduler.Api/ChurchScheduler.Api.http) to create a team and exercise event operations. Copy the created event ID into `@eventId` for the get and update requests. Stop the server with Ctrl+C. Use the `http` profile on port `5196` for the Android emulator setup. Keep connection strings outside Git. If your SQL Server uses a password, supply the full connection string through `ConnectionStrings__Scheduling` in your local environment.

Run the following from the repository root to compile the solution and run the Domain, Application, and API tests:

```powershell
dotnet test backend/ChurchScheduler.Api/ChurchScheduler.Api.slnx
```

Set `CENA_SQLSERVER_TEST_CONNECTION` to a dedicated disposable database to include the SQL Server integration test. It applies migrations and leaves uniquely named test records in that database.

## Secured API

The secured API is available when an Entra External ID API registration is configured. Set
`AzureAd__Instance` to the external tenant's HTTPS authority base, `AzureAd__TenantId` to its
directory ID, `AzureAd__ClientId` to the API registration's application ID, and
`AzureAd__Scope` to the short name of the delegated API scope. Apply the SQL Server migrations
before starting the API. The signing client needs an access token for the API and that scope.

Bootstrap an organization administrator by creating the organization, assigning its teams, and
adding the administrator's local user ID to `dbo.organization_admins`. An authenticated request
to the editor or invitation management creates the local user if needed. Use that person's
Entra tenant and object IDs to locate the row in `dbo.scheduling_users`. The reserved event
types require an eligible leader on the corresponding team.

## Team invitations

`POST /teams/{teamId}/invitations` takes `memberId` for an existing roster entry and
`recipientObjectId` for the intended user in the configured Entra tenant. Leaders can
invite members on their teams. Organization administrators can also invite leaders in their
organization. The invitation expires after seven days.

Deliver the returned token privately. The recipient signs in with the intended Entra account
and sends `{"token":"…"}` to `POST /invitations/redeem` to link their account to the roster.
Use `DELETE /teams/{teamId}/invitations/{invitationId}` to revoke an unused invitation.
The invitation ID is returned alongside the token at issue time.

Secured scheduling follows the [Phase 5 permission matrix](../docs/phase-5-permissions.md).
Administrators create teams through `POST /organizations/{organizationId}/teams`. Read your
assignments from `GET /me/schedule` and manage your declaration through
`/teams/{teamId}/events/{eventId}/availability/me`. The editor and assignment response
routes derive the acting roster member from the access token and local membership.
The mobile demo uses the legacy routes in unconfigured Development mode.

## Event address autocomplete

1. In a Google Cloud project with billing enabled, enable **Places API (New)** and create an API key restricted to that API. If the server has a fixed outbound IP address, restrict the key to that IP as well. See [Google's API key setup](https://developers.google.com/maps/documentation/places/web-service/get-api-key).
2. Set the key in the shell where you start the backend. The committed placeholder leaves autocomplete unavailable.

   ```powershell
   $env:GooglePlaces__ApiKey = 'YOUR_REAL_SERVER_KEY'
   dotnet run --project backend/ChurchScheduler.Api/ChurchScheduler.Api --launch-profile http
   ```

3. Connect the mobile app to the API using the [mobile leader setup](../mobile/README.md#connect-to-the-scheduling-api). Open **Events → Create Event**, type at least seven characters in **Location**, pause, and select one of the suggestions. The filled address is editable and saves as the event location.

The lookup routes are mapped in Development only because the scheduling API lacks server-side authentication. Run the development server on a trusted network. Before exposing these routes publicly, enforce authenticated leader authorization and rate limits. The key belongs on the backend. Review Google's [address storage and attribution policies](https://developers.google.com/maps/documentation/places/web-service/policies) before enabling the feature for public use.

## HTTP contract

| Method and route | Success | Expected failures |
| --- | --- | --- |
| `POST /teams` | `201` with a team and its `Location` | `400` invalid body, `409` duplicate team ID |
| `GET /teams` | `200` with teams ordered by ID | |
| `GET /teams/{teamId}` | `200` with the team | `404` missing team |
| `POST /teams/{teamId}/events` | `201` with an event and its `Location` | `400` invalid body, `404` missing team |
| `GET /teams/{teamId}/events` | `200` with events ordered by start time, then ID | `404` missing team |
| `GET /teams/{teamId}/events/{eventId}` | `200` with the event | `404` missing event for that team |
| `PUT /teams/{teamId}/events/{eventId}` | `200` with the updated event | `400` invalid body, `404` missing event for that team, `409` concurrent replacement |

Team IDs are supplied by the caller and use ASCII letters, digits, hyphens, and underscores. Event IDs are generated by the server. An existing team with no events returns an empty list. Set `?upcoming=true` to include only events whose starts are at or after the server's current instant.

Event writes require a nonblank title, start and end timestamps with offsets, and a recognized zone ID such as `America/Edmonton`. The end must be strictly after the start as an instant. A PUT replaces the editable fields, so an omitted description or location clears it. The event ID, owner, and status are preserved. New events start in `DRAFT`. New or rescheduled events must start today or later in their own time zone. Edits that preserve the schedule of a historical event are allowed.

Team routes below are relative to `/teams/{teamId}`. Event routes are relative to `/teams/{teamId}/events/{eventId}`.

Practice is reserved for leaders of the `worship` team. Use an editor route and include `editorUserId` for a Practice write. The API checks the persisted role in `team_members`, keyed by team ID and member ID, and returns `403` when that relationship does not grant eligibility. The local unauthenticated API uses the supplied development identity.

Thursday of Transformation is reserved for leaders of the `pastoral` team. Apply the migrations before running the updated API. The editor uses the persisted leader role, and a SQL Server trigger enforces eligibility for inserts and changes to the event type or owning team. Existing events retain their titles and remain readable.

| Screen or workflow | Request | Body fields or returned data |
| --- | --- | --- |
| Team Roster and Manage Team | Team `GET /members`, `PUT /members/{memberId}` | Member ID, name and role (`LEADER` or `MEMBER`) |
| Manage Team positions | Team `GET /positions`, `POST /positions` | Position ID and name |
| Event lifecycle | Event `POST /publish`, `POST /unpublish`, `POST /cancel` | Updated event |
| Event deletion | `DELETE /teams/{teamId}/events/{eventId}` | `204` for an upcoming draft or published event and its dependent records, `409` for a started or cancelled event |
| Event Details availability | Event `GET /availability`, `PUT /availability/{memberId}` | Status (`AVAILABLE` or `UNAVAILABLE`) |
| Clear availability | Event `DELETE /availability/{memberId}` | Clears the member's event declaration |
| Atomic mobile editor | Team `POST /events/editor`, Event `PUT /editor` | Event details and assignment selections. An update also includes the expected event fields and status. |
| Event Details assignments | Event `GET /assignments`, `POST /assignments` | Create with `positionId` and optional `memberId`. List includes the position and member names. |
| Manual reassignment | Event `PUT /assignments/{id}/assignee` | `memberId`, which may be null to unfill the position |
| Assignment response | Event `PUT /assignments/{id}/response` | Current `memberId` and `response` (`CONFIRMED` or `DECLINED`) |
| My Schedule | `GET /members/{memberId}/schedule` | The member's assignments on published events across teams |

Drafts can be published or cancelled, and published events can return to draft or be cancelled. Unpublishing removes the event from My Schedule and preserves its assignments. Cancellation is terminal and retains an event's assignments and availability for team managers. Cancelled events leave member schedules and reject edits, availability changes, assignment writes, and deletion. Existing statuses are preserved, including drafts previously converted by the legacy migration. Availability is advisory, with an absent record representing unknown availability. Multiple slots may use the same position. Reassigning a slot resets its response to pending. Members may update their response while the event is published.

Try the workflow locally by creating a team, adding a member and position, creating and editing a draft, recording availability, and assigning the member. Publish the event, submit a response, and read the event's assignments and the member's schedule. Restart the API with the same connection string to check persistence. The SQL Server integration test also exercises duplicate writes, cross-team references, invalid transitions, reassignment, and rollback after a constraint failure.

### Look up an event's assignments in PowerShell

Set the API URL and the exact event title. Parenthesize the collection request before piping it so PowerShell enumerates the events. A direct pipe from `Invoke-RestMethod` sends the entire response array as one item.

```powershell
$api = 'http://localhost:5196'
$eventTitle = 'Mobile API Test — Rehearsal'
$event = (Invoke-RestMethod "$api/teams/worship/events" -ErrorAction Stop) |
    Where-Object title -eq $eventTitle |
    Select-Object -First 1
if (-not $event) {
    throw "No Worship event found with title '$eventTitle'."
}

$event | Format-List id, title, status, location
$eventUrl = "$api/teams/worship/events/$($event.id)"
$assignments = Invoke-RestMethod "$eventUrl/assignments" -ErrorAction Stop
$assignments | Format-Table id, positionName, memberName, response
```

### Unpublish or delete fails after updating the app

Restart the development API from the same PowerShell session that supplied its database connection string. Once it starts, check `/openapi/v1.json` in Development for `POST /teams/{teamId}/events/{eventId}/unpublish` and `DELETE /teams/{teamId}/events/{eventId}`. If either route is absent, the app is reaching an older API build. A delete request can still return `409` when the event has already started.

## Design decisions

- The API owns the HTTP DTOs. `EventWriteRequest` is a record with nullable input fields so the endpoint can detect missing data. Description and location may remain null after validation. The endpoint resolves the zone ID to a `TimeZoneInfo`, and `EventResponse` exposes the identifier again.
- Application depends on Domain and defines the repository interfaces. Infrastructure implements those interfaces. API registers the implementations and handles status codes. Domain has no project, framework, or package references.
- The API uses a scoped EF Core context. SQL Server enforces the team foreign key and the event duration check. An event replacement compares against SQL Server's `rowversion` from the original read.
- The create endpoint validates the JSON and passes request cancellation through to the repositories. The use case checks that the team exists, creates the domain event, and awaits the insert. The endpoint maps the saved event to the response DTO and returns `201` with a GET URL.
- SQL Server filters and sorts team events before EF Core materializes them. The database stores the start and end as UTC instants, with separate offset minutes to retain the original API representation and a zone ID for local scheduling rules.
- `RequestTimingMiddleware` starts a stopwatch before calling the next delegate. Its response-completion callback logs the final status, elapsed time, and trace ID. The API reads `RequestTiming:Enabled` from configuration at startup. Set `RequestTiming__Enabled=false` in the environment to disable it.

## Historical PostgreSQL benchmark

Run `psql -X -d cena_scheduling -f backend/benchmark-upcoming-events.sql` against a PostgreSQL database on the pre-migration branch. Use the same host, port, and user as your API connection. The script uses temporary tables, loads 120,000 synthetic events, and prints a representative execution plan and 30 measured samples per variant after five warm-ups. The cutoff returned 841 events from the 60,000-event team.

| Local PostgreSQL 17 plan | Median execution time | p95 execution time |
| --- | ---: | ---: |
| Team index, time filter and sort | 18.807 ms | 19.568 ms |
| Composite team, start time and event ID index | 0.365 ms | 0.413 ms |

The composite index let PostgreSQL scan the matching range in display order. The baseline plan filtered 59,159 rows and sorted the result. These are database execution times from a synthetic temporary-table workload. The experiment did not measure the index's write overhead or API latency.

## Existing PostgreSQL records

The active EF Core migrations are in [`SqlServerMigrations/`](ChurchScheduler.Api/ChurchScheduler.Infrastructure/SqlServerMigrations). The [`Migrations/`](ChurchScheduler.Api/ChurchScheduler.Infrastructure/Migrations) directory contains the historical PostgreSQL migrations and is excluded from the current build.

The SQL Server migration creates a fresh schema and records its own migration history. It does not copy PostgreSQL data. For retained records, rehearse a consistent PostgreSQL export and staging import, preserve IDs and event offsets, load parent tables before dependents, and validate counts and values before switching the API. SQL Server generates fresh row versions. Existing restricted Pastoral event titles require a reviewed import procedure that preserves history and restores trigger enforcement before reopening writes.
