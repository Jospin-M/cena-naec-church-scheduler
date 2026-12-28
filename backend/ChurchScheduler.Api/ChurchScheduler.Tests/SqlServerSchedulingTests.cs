using System.Net;
using System.Net.Http.Json;
using System.Text.Json;
using ChurchScheduler.Api;
using ChurchScheduler.Application;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Infrastructure;
using Microsoft.EntityFrameworkCore.Migrations;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using ChurchScheduler.Infrastructure;
using Microsoft.Data.SqlClient;

namespace ChurchScheduler.Tests;

[TestClass]
public sealed class SqlServerSchedulingTests
{
    /// <summary>Verifies durable scheduling workflows and database conflict handling through a SQL Server-backed API.</summary>
    [TestMethod]
    public async Task MigrationPersistsEventsAcrossHostsAndRejectsConflictingWrites()
    {
        var connection = Environment.GetEnvironmentVariable("CENA_SQLSERVER_TEST_CONNECTION");
        if (string.IsNullOrWhiteSpace(connection))
        {
            Assert.Inconclusive("Set CENA_SQLSERVER_TEST_CONNECTION to a disposable SQL Server database.");
        }

        using var factory = new WebApplicationFactory<Program>();
        var teamId = $"music-{Guid.NewGuid():N}";
        var route = $"/teams/{teamId}/events";
        var start = new DateTimeOffset(2030, 1, 12, 9, 0, 0, TimeSpan.FromHours(-7));
        var request = new EventWriteRequest("Rehearsal", start, start.AddHours(1), "America/Edmonton");
        string eventId;

        await using (var firstHost = CreateHost())
        {
            await using var scope = firstHost.Services.CreateAsyncScope();
            var database = scope.ServiceProvider.GetRequiredService<SchedulingDbContext>();
            await VerifyLegacyEventsMigrateToDraftAsync(database);
            await DevelopmentSchedulingSeed.ApplyAsync(database);
            await DevelopmentSchedulingSeed.ApplyAsync(database);
            using var client = firstHost.CreateClient(ClientOptions());
            var team = new CreateTeamRequest(teamId, "Music Team");
            using var createdTeam = await client.PostAsJsonAsync("/teams", team);
            Assert.AreEqual(HttpStatusCode.Created, createdTeam.StatusCode);
            using var duplicateTeam = await client.PostAsJsonAsync("/teams", team);
            Assert.AreEqual(HttpStatusCode.Conflict, duplicateTeam.StatusCode);

            using var created = await client.PostAsJsonAsync(route, request);
            Assert.AreEqual(HttpStatusCode.Created, created.StatusCode);
            var saved = await created.Content.ReadFromJsonAsync<EventResponse>();
            Assert.IsNotNull(saved);
            eventId = saved.Id;
        }

        await using var restarted = CreateHost();
        using var restartedClient = restarted.CreateClient(ClientOptions());
        var listed = await restartedClient.GetFromJsonAsync<EventResponse[]>(route);
        Assert.IsNotNull(listed);
        var persisted = listed.Single();
        Assert.AreEqual(eventId, persisted.Id);
        Assert.IsTrue(start.EqualsExact(persisted.StartsAt));

        await using var staleScope = restarted.Services.CreateAsyncScope();
        var staleRepository = staleScope.ServiceProvider.GetRequiredService<IEventRepository>();
        var stale = await staleRepository.GetAsync(eventId, CancellationToken.None);
        Assert.IsNotNull(stale);
        using var edit = await restartedClient.PutAsJsonAsync($"{route}/{eventId}", request with { Title = "Updated" });
        Assert.AreEqual(HttpStatusCode.OK, edit.StatusCode);
        Assert.IsFalse(await staleRepository.TryUpdateAsync(stale, stale, CancellationToken.None));
        var updated = await restartedClient.GetFromJsonAsync<EventResponse>($"{route}/{eventId}");
        Assert.AreEqual("Updated", updated?.Title);

        var teamRoute = $"/teams/{teamId}";
        using var savedMember = await restartedClient.PutAsJsonAsync($"{teamRoute}/members/sam",
            new { Name = "Sam Member", Role = "MEMBER" });
        Assert.AreEqual(HttpStatusCode.OK, savedMember.StatusCode);
        using var position = await restartedClient.PostAsJsonAsync($"{teamRoute}/positions",
            new { Id = "vocals", Name = "Vocalist" });
        Assert.AreEqual(HttpStatusCode.Created, position.StatusCode);
        using var duplicatePosition = await restartedClient.PostAsJsonAsync($"{teamRoute}/positions",
            new { Id = "vocals-2", Name = "Vocalist" });
        Assert.AreEqual(HttpStatusCode.Conflict, duplicatePosition.StatusCode);

        var eventRoute = $"{route}/{eventId}";
        using var missingMember = await restartedClient.PutAsJsonAsync($"{eventRoute}/availability/outsider",
            new { Status = "AVAILABLE" });
        Assert.AreEqual(HttpStatusCode.NotFound, missingMember.StatusCode);
        using var availability = await restartedClient.PutAsJsonAsync($"{eventRoute}/availability/sam",
            new { Status = "AVAILABLE" });
        Assert.AreEqual(HttpStatusCode.OK, availability.StatusCode);
        using var revisedAvailability = await restartedClient.PutAsJsonAsync($"{eventRoute}/availability/sam",
            new { Status = "UNAVAILABLE" });
        Assert.AreEqual(HttpStatusCode.OK, revisedAvailability.StatusCode);
        var declarations = await restartedClient.GetFromJsonAsync<EventAvailability[]>($"{eventRoute}/availability");
        Assert.AreEqual("UNAVAILABLE", declarations?.Single().Status);

        await VerifyCrossTeamRollbackAsync(restartedClient, staleScope.ServiceProvider
            .GetRequiredService<SchedulingDbContext>(), teamId, eventId);
        await VerifyAssignmentWorkflowAsync(restartedClient, teamRoute, eventRoute);
        await VerifyIdentityScopeAsync(staleScope.ServiceProvider, teamId);
        await VerifyUpcomingDeletionAsync(restartedClient, teamRoute, staleScope.ServiceProvider
            .GetRequiredService<SchedulingDbContext>());
        await VerifyPracticeEligibilityAsync(restartedClient);
        await VerifyThursdayEligibilityAsync(restartedClient, staleScope.ServiceProvider
            .GetRequiredService<SchedulingDbContext>());
        var seedSlots = await restartedClient.GetFromJsonAsync<AssignmentDetails[]>(
            "/teams/worship/events/service-1/assignments");
        Assert.IsNotNull(seedSlots);
        Assert.HasCount(4, seedSlots);
        Assert.IsTrue(seedSlots.Any(slot => slot.MemberId is null && slot.Response == "PENDING"));

        var seedSchedule = await restartedClient.GetFromJsonAsync<JsonElement[]>("/members/member-1/schedule");
        Assert.IsNotNull(seedSchedule);
        string[] previewEventIds = ["service-3", "service-4", "service-5"];
        var previewEvents = seedSchedule
            .Select(row => row.GetProperty("event").Deserialize<EventResponse>(JsonSerializerOptions.Web)!)
            .Where(item => previewEventIds.Contains(item.Id) && item.TeamId == "worship" && item.Status == "PUBLISHED")
            .ToArray();
        CollectionAssert.AreEqual(previewEventIds, previewEvents.Select(item => item.Id).ToArray());
        Assert.IsTrue(previewEvents[0].StartsAt < previewEvents[1].StartsAt
            && previewEvents[1].StartsAt < previewEvents[2].StartsAt);

        // Each host uses the same database so the test can verify persistence across restarts.
        WebApplicationFactory<Program> CreateHost() => factory.WithWebHostBuilder(builder =>
            builder.ConfigureAppConfiguration((_, config) => config.AddInMemoryCollection(
                new Dictionary<string, string?> { ["ConnectionStrings:Scheduling"] = connection })));
    }

    private static async Task VerifyIdentityScopeAsync(IServiceProvider services, string teamId)
    {
        var database = services.GetRequiredService<SchedulingDbContext>();
        var identity = services.GetRequiredService<ISchedulingIdentity>();
        var externalUser = new ExternalUser(Guid.NewGuid(), Guid.NewGuid());
        var user = await identity.GetOrCreateUserAsync(externalUser, CancellationToken.None);
        Assert.AreEqual(user, await identity.GetOrCreateUserAsync(externalUser, CancellationToken.None));
        var admin = await identity.GetOrCreateUserAsync(externalUser with { ObjectId = Guid.NewGuid() },
            CancellationToken.None);
        var organization = Guid.NewGuid();

        await database.Database.ExecuteSqlInterpolatedAsync($"""
            INSERT INTO dbo.organizations (Id, Name) VALUES ({organization}, 'Identity scope test');
            UPDATE dbo.teams SET OrganizationId = {organization} WHERE Id = {teamId};
            INSERT INTO dbo.team_users (TeamId, MemberId, UserId) VALUES ({teamId}, 'alex', {user});
            INSERT INTO dbo.organization_admins (OrganizationId, UserId) VALUES ({organization}, {admin});
            """);

        Assert.AreEqual(new TeamAccess(teamId, "alex", true, false),
            await identity.GetTeamAccessAsync(teamId, user, CancellationToken.None));
        Assert.AreEqual(new TeamAccess(teamId, null, false, true),
            await identity.GetTeamAccessAsync(teamId, admin, CancellationToken.None));
        Assert.AreEqual(new TeamAccess("worship", null, false, false),
            await identity.GetTeamAccessAsync("worship", admin, CancellationToken.None));

        var scheduling = services.GetRequiredService<ITeamScheduling>();
        Assert.AreEqual(SchedulingResult.Forbidden, await scheduling.SaveMemberAsync(
            new TeamMember(teamId, "alex", "Alex Leader", "MEMBER"), CancellationToken.None, canManageLeaders: false));
        Assert.AreEqual(SchedulingResult.Forbidden, await scheduling.SaveMemberAsync(
            new TeamMember(teamId, "sam", "Sam Member", "LEADER"), CancellationToken.None, canManageLeaders: false));
        var accessible = await identity.ListAccessibleTeamsAsync(user, CancellationToken.None);
        Assert.AreEqual(teamId, accessible.Single().Id);

        var newTeam = new ChurchScheduler.Domain.Team($"identity-{Guid.NewGuid():N}", "Identity Team");
        Assert.AreEqual(SchedulingResult.Forbidden, await identity.CreateOrganizationTeamAsync(
            organization, user, newTeam, CancellationToken.None));
        Assert.AreEqual(SchedulingResult.Saved, await identity.CreateOrganizationTeamAsync(
            organization, admin, newTeam, CancellationToken.None));
        Assert.AreEqual(new TeamAccess(newTeam.Id, null, false, true),
            await identity.GetTeamAccessAsync(newTeam.Id, admin, CancellationToken.None));

        var events = services.GetRequiredService<IEventRepository>();
        var startsAt = DateTimeOffset.UtcNow.AddDays(2);
        var eventId = Guid.NewGuid().ToString("N");
        await events.AddAsync(new ChurchScheduler.Domain.Event(eventId, teamId, "Identity scope",
            startsAt, startsAt.AddHours(1), TimeZoneInfo.Utc, ChurchScheduler.Domain.Event.EventStatus.PUBLISHED, null, null),
            CancellationToken.None);
        var assignments = services.GetRequiredService<IAssignmentScheduling>();
        var created = await assignments.CreateAsync(teamId, eventId, "vocals", "alex", CancellationToken.None);
        Assert.AreEqual(SchedulingResult.Saved, created.Result);
        var queries = services.GetRequiredService<ISchedulingQueries>();
        var ownSchedule = await queries.ListOwnScheduleAsync(user, CancellationToken.None);
        Assert.AreEqual(eventId, ownSchedule.Single().Event.Id);
        Assert.IsEmpty(await queries.ListOwnScheduleAsync(admin, CancellationToken.None));

        var clock = new InvitationClock();
        var invitations = new SqlServerTeamInvitations(database, identity, clock);
        foreach (var memberId in new[] { "invited", "expired", "revoked", "leader-invite" })
        {
            Assert.AreEqual(SchedulingResult.Saved, await scheduling.SaveMemberAsync(new TeamMember(
                teamId, memberId, memberId, memberId == "leader-invite" ? "LEADER" : "MEMBER"), CancellationToken.None));
        }
        var recipient = externalUser with { ObjectId = Guid.NewGuid() };
        var denied = await invitations.IssueAsync(teamId, "leader-invite", recipient, user, CancellationToken.None);
        Assert.AreEqual(SchedulingResult.Forbidden, denied.Result);
        var adminIssue = await invitations.IssueAsync(teamId, "leader-invite", recipient, admin, CancellationToken.None);
        Assert.AreEqual(SchedulingResult.Saved, adminIssue.Result);

        var expired = await IssueAsync("expired");
        clock.Now = expired.ExpiresAt;
        Assert.AreEqual(SchedulingResult.Conflict,
            await invitations.RedeemAsync(expired.Token, recipient, CancellationToken.None));

        var revoked = await IssueAsync("revoked");
        Assert.AreEqual(SchedulingResult.Saved,
            await invitations.RevokeAsync(teamId, revoked.Id, user, CancellationToken.None));
        Assert.AreEqual(SchedulingResult.Conflict,
            await invitations.RedeemAsync(revoked.Token, recipient, CancellationToken.None));

        var invite = await IssueAsync("invited");
        Assert.AreEqual(SchedulingResult.Missing, await invitations.RedeemAsync(
            invite.Token, recipient with { ObjectId = Guid.NewGuid() }, CancellationToken.None));
        var attempts = await Task.WhenAll(RedeemInScopeAsync(), RedeemInScopeAsync());
        CollectionAssert.AreEquivalent(new[] { SchedulingResult.Saved, SchedulingResult.Conflict }, attempts);
        var linked = await identity.GetOrCreateUserAsync(recipient, CancellationToken.None);
        Assert.AreEqual(new TeamAccess(teamId, "invited", false, false),
            await identity.GetTeamAccessAsync(teamId, linked, CancellationToken.None));
        Assert.AreEqual(SchedulingResult.Conflict,
            await invitations.RedeemAsync(invite.Token, recipient, CancellationToken.None));

        async Task<IssuedInvitation> IssueAsync(string memberId)
        {
            var (result, invitation) = await invitations.IssueAsync(teamId, memberId, recipient, user, CancellationToken.None);
            Assert.AreEqual(SchedulingResult.Saved, result);
            return invitation ?? throw new AssertFailedException("Issuing an invitation must return its token.");
        }

        async Task<SchedulingResult> RedeemInScopeAsync()
        {
            await using var scope = services.CreateAsyncScope();
            var scoped = scope.ServiceProvider.GetRequiredService<ITeamInvitations>();
            return await scoped.RedeemAsync(invite.Token, recipient, CancellationToken.None);
        }
    }

    private sealed class InvitationClock : TimeProvider
    {
        internal DateTimeOffset Now { get; set; } = DateTimeOffset.UtcNow;
        public override DateTimeOffset GetUtcNow() => Now;
    }

    /// <summary>Verifies that a cross-team foreign key failure rolls back an earlier write in the same transaction.</summary>
    private static async Task VerifyCrossTeamRollbackAsync(
        HttpClient client, SchedulingDbContext database, string teamId, string eventId)
    {
        await using (var transaction = await database.Database.BeginTransactionAsync())
        {
            await database.Database.ExecuteSqlInterpolatedAsync($"""
                INSERT INTO team_positions ("TeamId", "Id", "Name") VALUES ({teamId}, 'rollback-check', 'Rollback Check')
                """);
            var violation = await Assert.ThrowsExactlyAsync<SqlException>(async () =>
                await database.Database.ExecuteSqlInterpolatedAsync($"""
                    INSERT INTO assignments ("Id", "TeamId", "EventId", "PositionId", "MemberId", "Response")
                    VALUES ({Guid.NewGuid().ToString("N")}, {teamId}, {eventId}, 'greeter', 'sam', 'PENDING')
                    """));
            Assert.AreEqual(547, violation.Number);
            StringAssert.Contains(violation.Message, "FK_assignments_team_positions_TeamId_PositionId");
        }

        var positions = await client.GetFromJsonAsync<TeamPosition[]>($"/teams/{teamId}/positions");
        Assert.IsNotNull(positions);
        Assert.IsFalse(positions.Any(position => position.Id == "rollback-check"));
    }

    /// <summary>Upgrades an old cancelled row and checks that the event and its assignment are preserved.</summary>
    private static async Task VerifyLegacyEventsMigrateToDraftAsync(SchedulingDbContext database)
    {
        const string migration = "20261208090000_RemoveCancelledEvents";
        if (!(await database.Database.GetPendingMigrationsAsync()).Contains(migration))
        {
            await database.Database.MigrateAsync();
            return;
        }

        await database.GetService<IMigrator>().MigrateAsync("20261208031503_InitialSqlServerScheduling");
        await DevelopmentSchedulingSeed.ApplyAsync(database);
        await database.Database.ExecuteSqlRawAsync("""
            UPDATE dbo.events SET [Status] = 'CANCELLED' WHERE [Id] = 'service-1';
            """);
        await database.Database.MigrateAsync();
        var events = new SqlServerEventRepository(database);
        var migrated = await events.GetAsync("service-1", CancellationToken.None);
        Assert.AreEqual(ChurchScheduler.Domain.Event.EventStatus.DRAFT, migrated?.Status);
        Assert.IsTrue(await database.Set<ChurchScheduler.Domain.ManualAssignment>()
            .AnyAsync(row => row.EventId == "service-1"));
        await database.Database.ExecuteSqlRawAsync("""
            UPDATE dbo.events SET [Status] = 'PUBLISHED' WHERE [Id] = 'service-1';
            """);
    }

    /// <summary>Exercises assignment creation, publication, responses, reassignment, schedule reads, and cancellation.</summary>
    private static async Task VerifyAssignmentWorkflowAsync(HttpClient client, string teamRoute, string eventRoute)
    {
        using var member = await client.PutAsJsonAsync($"{teamRoute}/members/alex",
            new { Name = "Alex Leader", Role = "LEADER" });
        Assert.AreEqual(HttpStatusCode.OK, member.StatusCode);
        var route = $"{eventRoute}/assignments";
        using var wrongPosition = await client.PostAsJsonAsync(route,
            new { PositionId = "greeter", MemberId = "sam" });
        Assert.AreEqual(HttpStatusCode.NotFound, wrongPosition.StatusCode);
        using var wrongMember = await client.PostAsJsonAsync(route,
            new { PositionId = "vocals", MemberId = "member-4" });
        Assert.AreEqual(HttpStatusCode.NotFound, wrongMember.StatusCode);
        using var created = await client.PostAsJsonAsync(route, new { PositionId = "vocals", MemberId = "sam" });
        Assert.AreEqual(HttpStatusCode.Created, created.StatusCode);
        var slot = await created.Content.ReadFromJsonAsync<JsonElement>();
        Assert.AreEqual("PENDING", slot.GetProperty("response").GetString());
        var assignment = $"{route}/{slot.GetProperty("id").GetString()}";

        using var early = await client.PutAsJsonAsync($"{assignment}/response",
            new { MemberId = "sam", Response = "CONFIRMED" });
        Assert.AreEqual(HttpStatusCode.Conflict, early.StatusCode);
        using var published = await client.PostAsync($"{eventRoute}/publish", null);
        Assert.AreEqual(HttpStatusCode.OK, published.StatusCode);
        using var duplicatePublish = await client.PostAsync($"{eventRoute}/publish", null);
        Assert.AreEqual(HttpStatusCode.Conflict, duplicatePublish.StatusCode);
        using var confirmed = await client.PutAsJsonAsync($"{assignment}/response",
            new { MemberId = "sam", Response = "CONFIRMED" });
        Assert.AreEqual(HttpStatusCode.NoContent, confirmed.StatusCode);
        var schedule = await client.GetFromJsonAsync<JsonElement[]>("/members/sam/schedule");
        Assert.IsNotNull(schedule);
        Assert.IsTrue(schedule.Any(item => item.GetProperty("assignment").GetProperty("id").GetString()
            == slot.GetProperty("id").GetString()));
        using var unpublished = await client.PostAsync($"{eventRoute}/unpublish", null);
        Assert.AreEqual(HttpStatusCode.OK, unpublished.StatusCode);
        Assert.AreEqual("DRAFT", (await unpublished.Content.ReadFromJsonAsync<EventResponse>())?.Status);
        var hiddenSchedule = await client.GetFromJsonAsync<JsonElement[]>("/members/sam/schedule");
        Assert.IsNotNull(hiddenSchedule);
        Assert.IsFalse(hiddenSchedule.Any(item => item.GetProperty("assignment").GetProperty("id").GetString()
            == slot.GetProperty("id").GetString()));
        var draftAssignments = await client.GetFromJsonAsync<AssignmentDetails[]>(route);
        Assert.AreEqual("CONFIRMED", draftAssignments?.Single().Response);
        using var republished = await client.PostAsync($"{eventRoute}/publish", null);
        Assert.AreEqual(HttpStatusCode.OK, republished.StatusCode);
        using var reassigned = await client.PutAsJsonAsync($"{assignment}/assignee", new { MemberId = "alex" });
        Assert.AreEqual(HttpStatusCode.NoContent, reassigned.StatusCode);
        using var staleResponse = await client.PutAsJsonAsync($"{assignment}/response",
            new { MemberId = "sam", Response = "DECLINED" });
        Assert.AreEqual(HttpStatusCode.Conflict, staleResponse.StatusCode);
        var assignments = await client.GetFromJsonAsync<AssignmentDetails[]>(route);
        Assert.AreEqual("PENDING", assignments?.Single().Response);
        Assert.AreEqual("Alex Leader", assignments?.Single().MemberName);
        using var declined = await client.PutAsJsonAsync($"{assignment}/response",
            new { MemberId = "alex", Response = "DECLINED" });
        Assert.AreEqual(HttpStatusCode.NoContent, declined.StatusCode);
        using var cancelled = await client.PostAsync($"{eventRoute}/cancel", null);
        Assert.AreEqual(HttpStatusCode.OK, cancelled.StatusCode);
        var cancelledEvent = await cancelled.Content.ReadFromJsonAsync<EventResponse>();
        Assert.IsNotNull(cancelledEvent);
        Assert.AreEqual("CANCELLED", cancelledEvent.Status);
        var afterCancellation = await client.GetFromJsonAsync<JsonElement[]>("/members/alex/schedule");
        Assert.IsNotNull(afterCancellation);
        Assert.IsFalse(afterCancellation.Any(item => item.GetProperty("assignment").GetProperty("id").GetString()
            == slot.GetProperty("id").GetString()));
        foreach (var action in new[] { "publish", "unpublish", "cancel" })
        {
            using var rejected = await client.PostAsync($"{eventRoute}/{action}", null);
            Assert.AreEqual(HttpStatusCode.Conflict, rejected.StatusCode);
        }

        var fields = new EventWriteRequest(cancelledEvent.Title, cancelledEvent.StartsAt, cancelledEvent.EndsAt,
            cancelledEvent.TimeZoneId, cancelledEvent.Description, cancelledEvent.Location);
        using var edit = await client.PutAsJsonAsync(eventRoute, fields with { Title = "Rejected change" });
        Assert.AreEqual(HttpStatusCode.Conflict, edit.StatusCode);
        using var editor = await client.PutAsJsonAsync($"{eventRoute}/editor", new
        {
            Event = fields with { Title = "Rejected editor change" }, Expected = fields, ExpectedStatus = "CANCELLED"
        });
        Assert.AreEqual(HttpStatusCode.Conflict, editor.StatusCode);
        using var deleted = await client.DeleteAsync(eventRoute);
        Assert.AreEqual(HttpStatusCode.Conflict, deleted.StatusCode);
        using var extraSlot = await client.PostAsJsonAsync(route, new { PositionId = "vocals", MemberId = "sam" });
        Assert.AreEqual(HttpStatusCode.Conflict, extraSlot.StatusCode);
        using var reassignment = await client.PutAsJsonAsync($"{assignment}/assignee", new { MemberId = "sam" });
        Assert.AreEqual(HttpStatusCode.Conflict, reassignment.StatusCode);
        using var late = await client.PutAsJsonAsync($"{assignment}/response",
            new { MemberId = "alex", Response = "CONFIRMED" });
        Assert.AreEqual(HttpStatusCode.Conflict, late.StatusCode);
        using var availability = await client.PutAsJsonAsync($"{eventRoute}/availability/sam", new { Status = "AVAILABLE" });
        Assert.AreEqual(HttpStatusCode.Conflict, availability.StatusCode);
        using var cleared = await client.DeleteAsync($"{eventRoute}/availability/sam");
        Assert.AreEqual(HttpStatusCode.Conflict, cleared.StatusCode);

        var persisted = await client.GetFromJsonAsync<EventResponse>(eventRoute);
        Assert.AreEqual(cancelledEvent, persisted);
        var retainedAssignments = await client.GetFromJsonAsync<AssignmentDetails[]>(route);
        Assert.AreEqual("DECLINED", retainedAssignments?.Single().Response);
        var retainedAvailability = await client.GetFromJsonAsync<EventAvailability[]>($"{eventRoute}/availability");
        Assert.AreEqual("UNAVAILABLE", retainedAvailability?.Single().Status);
    }

    /// <summary>Exercises deletion of draft and published events and rejects deleting started events.</summary>
    private static async Task VerifyUpcomingDeletionAsync(
        HttpClient client, string teamRoute, SchedulingDbContext database)
    {
        var start = DateTimeOffset.UtcNow.AddDays(1);
        var request = new EventWriteRequest("Deletion check", start, start.AddHours(1), "UTC");
        foreach (var shouldPublish in new[] { false, true })
        {
            using var created = await client.PostAsJsonAsync($"{teamRoute}/events", request);
            var saved = await created.Content.ReadFromJsonAsync<EventResponse>();
            Assert.IsNotNull(saved);
            var route = $"{teamRoute}/events/{saved.Id}";
            using var availability = await client.PutAsJsonAsync($"{route}/availability/sam", new { Status = "AVAILABLE" });
            Assert.AreEqual(HttpStatusCode.OK, availability.StatusCode);
            using var assignment = await client.PostAsJsonAsync($"{route}/assignments",
                new { PositionId = "vocals", MemberId = "sam" });
            Assert.AreEqual(HttpStatusCode.Created, assignment.StatusCode);
            if (shouldPublish)
            {
                using var published = await client.PostAsync($"{route}/publish", null);
                Assert.AreEqual(HttpStatusCode.OK, published.StatusCode);
            }

            using var deleted = await client.DeleteAsync(route);
            Assert.AreEqual(HttpStatusCode.NoContent, deleted.StatusCode);
            using var missing = await client.GetAsync(route);
            Assert.AreEqual(HttpStatusCode.NotFound, missing.StatusCode);
        }

        using var past = await client.PostAsJsonAsync($"{teamRoute}/events", request);
        var pastEvent = await past.Content.ReadFromJsonAsync<EventResponse>();
        Assert.IsNotNull(pastEvent);
        await database.Database.ExecuteSqlInterpolatedAsync($"""
            UPDATE dbo.events SET [StartsAt] = {start.AddDays(-2)}, [EndsAt] = {start.AddDays(-2).AddHours(1)}
            WHERE [Id] = {pastEvent.Id};
            """);
        using var conflict = await client.DeleteAsync($"{teamRoute}/events/{pastEvent.Id}");
        Assert.AreEqual(HttpStatusCode.Conflict, conflict.StatusCode);
    }

    /// <summary>Checks the persisted team role on Practice creation and updates, including after demotion.</summary>
    private static async Task VerifyPracticeEligibilityAsync(HttpClient client)
    {
        const string worshipEvents = "/teams/worship/events";
        var editorId = $"practice-leader-{Guid.NewGuid():N}";
        var membershipRoute = $"/teams/worship/members/{editorId}";
        using var membership = await client.PutAsJsonAsync(membershipRoute,
            new { Name = "Practice test leader", Role = "LEADER" });
        Assert.AreEqual(HttpStatusCode.OK, membership.StatusCode);

        var start = DateTimeOffset.FromUnixTimeSeconds(DateTimeOffset.UtcNow.AddDays(1).ToUnixTimeSeconds());
        var practice = new EventWriteRequest("Practice", start, start.AddHours(1), "UTC");
        using var direct = await client.PostAsJsonAsync(worshipEvents, practice with { Title = " practice " });
        Assert.AreEqual(HttpStatusCode.Forbidden, direct.StatusCode);
        using var missingEditor = await client.PostAsJsonAsync($"{worshipEvents}/editor", new { Event = practice });
        Assert.AreEqual(HttpStatusCode.Forbidden, missingEditor.StatusCode);
        using var member = await client.PostAsJsonAsync($"{worshipEvents}/editor",
            new { Event = practice, EditorUserId = "member-1" });
        Assert.AreEqual(HttpStatusCode.Forbidden, member.StatusCode);
        using var differentTeam = await client.PostAsJsonAsync("/teams/welcome/events/editor",
            new { Event = practice, EditorUserId = "member-4" });
        Assert.AreEqual(HttpStatusCode.Forbidden, differentTeam.StatusCode);

        using var created = await client.PostAsJsonAsync($"{worshipEvents}/editor",
            new { Event = practice, EditorUserId = editorId });
        Assert.AreEqual(HttpStatusCode.Created, created.StatusCode);
        var saved = await created.Content.ReadFromJsonAsync<EventResponse>();
        Assert.IsNotNull(saved);
        Assert.AreEqual("Practice", saved.Title);
        var eventRoute = $"{worshipEvents}/{saved.Id}";
        using var directUpdate = await client.PutAsJsonAsync(eventRoute, practice with { Title = "PRACTICE" });
        Assert.AreEqual(HttpStatusCode.Forbidden, directUpdate.StatusCode);

        var update = new
        {
            Event = practice with { Location = "Choir room" },
            Expected = practice,
            ExpectedStatus = "DRAFT",
            EditorUserId = editorId
        };
        using var updated = await client.PutAsJsonAsync($"{eventRoute}/editor", update);
        Assert.AreEqual(HttpStatusCode.OK, updated.StatusCode);
        using var published = await client.PostAsync($"{eventRoute}/publish", null);
        Assert.AreEqual(HttpStatusCode.OK, published.StatusCode);
        var publishedEdit = update with
        {
            Expected = update.Event,
            ExpectedStatus = "PUBLISHED",
            Event = update.Event with { Description = "Published Practice notes" }
        };
        using var editedPublished = await client.PutAsJsonAsync($"{eventRoute}/editor", publishedEdit);
        Assert.AreEqual(HttpStatusCode.OK, editedPublished.StatusCode);
        var persisted = await client.GetFromJsonAsync<EventResponse>(eventRoute);
        Assert.AreEqual("PUBLISHED", persisted?.Status);
        Assert.AreEqual("Published Practice notes", persisted?.Description);

        using var demoted = await client.PutAsJsonAsync(membershipRoute,
            new { Name = "Practice test member", Role = "MEMBER" });
        Assert.AreEqual(HttpStatusCode.OK, demoted.StatusCode);
        using var forbidden = await client.PutAsJsonAsync($"{eventRoute}/editor", publishedEdit with { Expected = publishedEdit.Event });
        Assert.AreEqual(HttpStatusCode.Forbidden, forbidden.StatusCode);
    }

    /// <summary>Checks the editor and direct database writes against Pastoral leadership.</summary>
    private static async Task VerifyThursdayEligibilityAsync(HttpClient client, SchedulingDbContext database)
    {
        const string pastoralEvents = "/teams/pastoral/events";
        var seededRoster = await client.GetFromJsonAsync<TeamMember[]>("/teams/pastoral/members");
        Assert.IsNotNull(seededRoster);
        Assert.IsTrue(seededRoster.Any(member => member.MemberId == "pastoral-leader" && member.Role == "LEADER"));
        using var team = await client.PostAsJsonAsync("/teams", new CreateTeamRequest("pastoral", "Pastoral"));
        Assert.IsTrue(team.StatusCode is HttpStatusCode.Created or HttpStatusCode.Conflict);

        var leaderId = $"pastoral-leader-{Guid.NewGuid():N}";
        using var membership = await client.PutAsJsonAsync($"/teams/pastoral/members/{leaderId}",
            new { Name = "Pastoral test leader", Role = "LEADER" });
        Assert.AreEqual(HttpStatusCode.OK, membership.StatusCode);
        var start = DateTimeOffset.FromUnixTimeSeconds(DateTimeOffset.UtcNow.AddDays(1).ToUnixTimeSeconds());
        var request = new EventWriteRequest("Thursday of Transformation", start, start.AddHours(1), "UTC");

        using var worship = await client.PostAsJsonAsync("/teams/worship/events/editor",
            new { Event = request, EditorUserId = "leader-1" });
        Assert.AreEqual(HttpStatusCode.Forbidden, worship.StatusCode);
        using var wrongTeam = await client.PostAsJsonAsync("/teams/worship/events/editor",
            new { Event = request, EditorUserId = leaderId });
        Assert.AreEqual(HttpStatusCode.Forbidden, wrongTeam.StatusCode);
        using var direct = await client.PostAsJsonAsync(pastoralEvents, request);
        Assert.AreEqual(HttpStatusCode.Forbidden, direct.StatusCode);
        using var created = await client.PostAsJsonAsync($"{pastoralEvents}/editor",
            new { Event = request, EditorUserId = leaderId });
        Assert.AreEqual(HttpStatusCode.Created, created.StatusCode);
        var saved = await created.Content.ReadFromJsonAsync<EventResponse>();
        Assert.IsNotNull(saved);

        using var ordinary = await client.PostAsJsonAsync(pastoralEvents, request with { Title = "Ordinary event" });
        var ordinaryEvent = await ordinary.Content.ReadFromJsonAsync<EventResponse>();
        Assert.IsNotNull(ordinaryEvent);
        const string alternateTitle = "\tTHURSDAY OF TRANSFORMATION ";
        var updateError = await Assert.ThrowsExactlyAsync<SqlException>(() =>
            database.Database.ExecuteSqlInterpolatedAsync(
                $"""UPDATE events SET "Title" = {alternateTitle} WHERE "Id" = {ordinaryEvent.Id}"""));
        Assert.AreEqual(51001, updateError.Number);

        var newId = Guid.NewGuid().ToString("N");
        var insertError = await Assert.ThrowsExactlyAsync<SqlException>(() =>
            database.Database.ExecuteSqlInterpolatedAsync($"""
                INSERT INTO events ("Id", "TeamId", "Title", "StartsAt", "EndsAt", "StartOffsetMinutes",
                                    "EndOffsetMinutes", "TimeZoneId", "Status")
                VALUES ({newId}, 'pastoral', {request.Title}, {start}, {start.AddHours(1)}, 0, 0, 'UTC', 'DRAFT')
                """));
        Assert.AreEqual(51001, insertError.Number);

        var eventRoute = $"{pastoralEvents}/{saved.Id}";
        var update = new { Event = request with { Location = "Sanctuary" }, Expected = request,
            ExpectedStatus = "DRAFT", EditorUserId = leaderId };
        using var allowed = await client.PutAsJsonAsync($"{eventRoute}/editor", update);
        Assert.AreEqual(HttpStatusCode.OK, allowed.StatusCode);
        using var demoted = await client.PutAsJsonAsync($"/teams/pastoral/members/{leaderId}",
            new { Name = "Pastoral test member", Role = "MEMBER" });
        Assert.AreEqual(HttpStatusCode.OK, demoted.StatusCode);
        using var denied = await client.PutAsJsonAsync($"{eventRoute}/editor", update with { Expected = update.Event });
        Assert.AreEqual(HttpStatusCode.Forbidden, denied.StatusCode);
    }

    /// <summary>Uses HTTPS for integration requests so the test client reaches the endpoints directly.</summary>
    private static WebApplicationFactoryClientOptions ClientOptions() =>
        new() { BaseAddress = new Uri("https://localhost") };
}
