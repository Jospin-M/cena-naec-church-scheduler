using System.Net;
using System.Net.Http.Json;
using System.Text.Json;
using ChurchScheduler.Api;
using ChurchScheduler.Application;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using ChurchScheduler.Infrastructure;
using Npgsql;

namespace ChurchScheduler.Tests;

[TestClass]
public sealed class PostgresSchedulingTests
{
    private const string MemberId = "f4062a7d-3b81-4ed2-989a-76908956fbe7";
    private const string LeaderId = "bcd1117a-4263-425a-8a94-1bfaf02c37b2";

    /// <summary>Verifies durable scheduling workflows and database conflict handling through a PostgreSQL-backed API.</summary>
    [TestMethod]
    public async Task MigrationPersistsEventsAcrossHostsAndRejectsConflictingWrites()
    {
        var connection = Environment.GetEnvironmentVariable("CENA_POSTGRES_TEST_CONNECTION");
        if (string.IsNullOrWhiteSpace(connection))
        {
            Assert.Inconclusive("Set CENA_POSTGRES_TEST_CONNECTION to a disposable PostgreSQL database.");
        }

        using var factory = new WebApplicationFactory<Program>();
        var teamId = Guid.NewGuid().ToString();
        var positionId = Guid.NewGuid().ToString();
        var route = $"/teams/{teamId}/events";
        var start = new DateTimeOffset(2030, 1, 12, 9, 0, 0, TimeSpan.FromHours(-7));
        var request = new EventWriteRequest("Rehearsal", start, start.AddHours(1), "America/Edmonton");
        string eventId;

        await using (var firstHost = CreateHost())
        {
            await using var scope = firstHost.Services.CreateAsyncScope();
            var database = scope.ServiceProvider.GetRequiredService<SchedulingDbContext>();
            await database.Database.MigrateAsync();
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
        using var savedMember = await restartedClient.PutAsJsonAsync($"{teamRoute}/members/{MemberId}",
            new { Name = "Sam Member", Role = "MEMBER" });
        Assert.AreEqual(HttpStatusCode.OK, savedMember.StatusCode);
        using var position = await restartedClient.PostAsJsonAsync($"{teamRoute}/positions",
            new { Id = positionId, Name = "Vocalist" });
        Assert.AreEqual(HttpStatusCode.Created, position.StatusCode);
        using var duplicatePosition = await restartedClient.PostAsJsonAsync($"{teamRoute}/positions",
            new { Id = Guid.NewGuid().ToString(), Name = "Vocalist" });
        Assert.AreEqual(HttpStatusCode.Conflict, duplicatePosition.StatusCode);

        var eventRoute = $"{route}/{eventId}";
        using var missingMember = await restartedClient.PutAsJsonAsync($"{eventRoute}/availability/outsider",
            new { Status = "AVAILABLE" });
        Assert.AreEqual(HttpStatusCode.NotFound, missingMember.StatusCode);
        using var availability = await restartedClient.PutAsJsonAsync($"{eventRoute}/availability/{MemberId}",
            new { Status = "AVAILABLE" });
        Assert.AreEqual(HttpStatusCode.OK, availability.StatusCode);
        using var revisedAvailability = await restartedClient.PutAsJsonAsync($"{eventRoute}/availability/{MemberId}",
            new { Status = "UNAVAILABLE" });
        Assert.AreEqual(HttpStatusCode.OK, revisedAvailability.StatusCode);
        var declarations = await restartedClient.GetFromJsonAsync<EventAvailability[]>($"{eventRoute}/availability");
        Assert.AreEqual("UNAVAILABLE", declarations?.Single().Status);

        await VerifyAssignmentWorkflowAsync(restartedClient, teamRoute, eventRoute, positionId);
        await VerifyUpcomingDeletionAsync(restartedClient, teamRoute, positionId);
        await VerifyPracticeEligibilityAsync(restartedClient);
        await VerifyThursdayEligibilityAsync(restartedClient, staleScope.ServiceProvider
            .GetRequiredService<SchedulingDbContext>());
        await VerifyCrossTeamRollbackAsync(restartedClient, staleScope.ServiceProvider
            .GetRequiredService<SchedulingDbContext>(), teamId, eventId);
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

    /// <summary>Verifies that a cross-team foreign key failure rolls back an earlier write in the same transaction.</summary>
    private static async Task VerifyCrossTeamRollbackAsync(
        HttpClient client, SchedulingDbContext database, string teamId, string eventId)
    {
        await using (var transaction = await database.Database.BeginTransactionAsync())
        {
            await database.Database.ExecuteSqlInterpolatedAsync($"""
                INSERT INTO team_positions ("TeamId", "Id", "Name") VALUES ({teamId}, 'rollback-check', 'Rollback Check')
                """);
            var violation = await Assert.ThrowsExactlyAsync<PostgresException>(async () =>
                await database.Database.ExecuteSqlInterpolatedAsync($"""
                    INSERT INTO assignments ("Id", "TeamId", "EventId", "PositionId", "MemberId", "Response")
                    VALUES ({Guid.NewGuid().ToString("N")}, {teamId}, {eventId}, 'greeter', 'sam', 'PENDING')
                    """));
            Assert.AreEqual(PostgresErrorCodes.ForeignKeyViolation, violation.SqlState);
            Assert.AreEqual("FK_assignments_team_positions_TeamId_PositionId", violation.ConstraintName);
        }

        var positions = await client.GetFromJsonAsync<TeamPosition[]>($"/teams/{teamId}/positions");
        Assert.IsNotNull(positions);
        Assert.IsFalse(positions.Any(position => position.Id == "rollback-check"));
    }

    /// <summary>Exercises assignment creation, publication, responses, reassignment, schedule reads, and cancellation.</summary>
    private static async Task VerifyAssignmentWorkflowAsync(HttpClient client, string teamRoute, string eventRoute, string positionId)
    {
        using var member = await client.PutAsJsonAsync($"{teamRoute}/members/{LeaderId}",
            new { Name = "Alex Leader", Role = "LEADER" });
        Assert.AreEqual(HttpStatusCode.OK, member.StatusCode);
        var route = $"{eventRoute}/assignments";
        using var wrongPosition = await client.PostAsJsonAsync(route,
            new { PositionId = "greeter", MemberId = MemberId });
        Assert.AreEqual(HttpStatusCode.NotFound, wrongPosition.StatusCode);
        using var wrongMember = await client.PostAsJsonAsync(route,
            new { PositionId = positionId, MemberId = "member-4" });
        Assert.AreEqual(HttpStatusCode.NotFound, wrongMember.StatusCode);
        using var created = await client.PostAsJsonAsync(route, new { PositionId = positionId, MemberId = MemberId });
        Assert.AreEqual(HttpStatusCode.Created, created.StatusCode);
        var slot = await created.Content.ReadFromJsonAsync<JsonElement>();
        Assert.AreEqual("PENDING", slot.GetProperty("response").GetString());
        Assert.IsTrue(Guid.TryParseExact(slot.GetProperty("id").GetString(), "D", out _));
        var assignment = $"{route}/{slot.GetProperty("id").GetString()}";

        using var early = await client.PutAsJsonAsync($"{assignment}/response",
            new { MemberId = MemberId, Response = "CONFIRMED" });
        Assert.AreEqual(HttpStatusCode.Conflict, early.StatusCode);
        using var published = await client.PostAsync($"{eventRoute}/publish", null);
        Assert.AreEqual(HttpStatusCode.OK, published.StatusCode);
        using var duplicatePublish = await client.PostAsync($"{eventRoute}/publish", null);
        Assert.AreEqual(HttpStatusCode.Conflict, duplicatePublish.StatusCode);
        using var confirmed = await client.PutAsJsonAsync($"{assignment}/response",
            new { MemberId = MemberId, Response = "CONFIRMED" });
        Assert.AreEqual(HttpStatusCode.NoContent, confirmed.StatusCode);
        var schedule = await client.GetFromJsonAsync<JsonElement[]>($"/members/{MemberId}/schedule");
        Assert.IsNotNull(schedule);
        Assert.IsTrue(schedule.Any(item => item.GetProperty("assignment").GetProperty("id").GetString()
            == slot.GetProperty("id").GetString()));
        using var unpublished = await client.PostAsync($"{eventRoute}/unpublish", null);
        Assert.AreEqual(HttpStatusCode.OK, unpublished.StatusCode);
        Assert.AreEqual("DRAFT", (await unpublished.Content.ReadFromJsonAsync<EventResponse>())?.Status);
        var hiddenSchedule = await client.GetFromJsonAsync<JsonElement[]>($"/members/{MemberId}/schedule");
        Assert.IsNotNull(hiddenSchedule);
        Assert.IsFalse(hiddenSchedule.Any(item => item.GetProperty("assignment").GetProperty("id").GetString()
            == slot.GetProperty("id").GetString()));
        var draftAssignments = await client.GetFromJsonAsync<AssignmentDetails[]>(route);
        Assert.AreEqual("CONFIRMED", draftAssignments?.Single().Response);
        using var republished = await client.PostAsync($"{eventRoute}/publish", null);
        Assert.AreEqual(HttpStatusCode.OK, republished.StatusCode);
        using var reassigned = await client.PutAsJsonAsync($"{assignment}/assignee", new { MemberId = LeaderId });
        Assert.AreEqual(HttpStatusCode.NoContent, reassigned.StatusCode);
        using var staleResponse = await client.PutAsJsonAsync($"{assignment}/response",
            new { MemberId = MemberId, Response = "DECLINED" });
        Assert.AreEqual(HttpStatusCode.Conflict, staleResponse.StatusCode);
        var assignments = await client.GetFromJsonAsync<AssignmentDetails[]>(route);
        Assert.AreEqual("PENDING", assignments?.Single().Response);
        Assert.AreEqual("Alex Leader", assignments?.Single().MemberName);
        using var declined = await client.PutAsJsonAsync($"{assignment}/response",
            new { MemberId = LeaderId, Response = "DECLINED" });
        Assert.AreEqual(HttpStatusCode.NoContent, declined.StatusCode);
        using var cancelled = await client.PostAsync($"{eventRoute}/cancel", null);
        Assert.AreEqual(HttpStatusCode.OK, cancelled.StatusCode);
        var afterCancellation = await client.GetFromJsonAsync<JsonElement[]>($"/members/{LeaderId}/schedule");
        Assert.IsNotNull(afterCancellation);
        Assert.IsFalse(afterCancellation.Any(item => item.GetProperty("assignment").GetProperty("id").GetString()
            == slot.GetProperty("id").GetString()));
        using var reopened = await client.PostAsync($"{eventRoute}/publish", null);
        Assert.AreEqual(HttpStatusCode.Conflict, reopened.StatusCode);
        using var late = await client.PutAsJsonAsync($"{assignment}/response",
            new { MemberId = LeaderId, Response = "CONFIRMED" });
        Assert.AreEqual(HttpStatusCode.Conflict, late.StatusCode);
    }

    /// <summary>Exercises deletion of draft and published events and rejects deleting started events.</summary>
    private static async Task VerifyUpcomingDeletionAsync(HttpClient client, string teamRoute, string positionId)
    {
        var start = DateTimeOffset.UtcNow.AddDays(1);
        var request = new EventWriteRequest("Deletion check", start, start.AddHours(1), "UTC");
        foreach (var shouldPublish in new[] { false, true })
        {
            using var created = await client.PostAsJsonAsync($"{teamRoute}/events", request);
            var saved = await created.Content.ReadFromJsonAsync<EventResponse>();
            Assert.IsNotNull(saved);
            var route = $"{teamRoute}/events/{saved.Id}";
            using var availability = await client.PutAsJsonAsync($"{route}/availability/{MemberId}", new { Status = "AVAILABLE" });
            Assert.AreEqual(HttpStatusCode.OK, availability.StatusCode);
            using var assignment = await client.PostAsJsonAsync($"{route}/assignments",
                new { PositionId = positionId, MemberId = MemberId });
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

        using var past = await client.PostAsJsonAsync($"{teamRoute}/events",
            request with { StartsAt = start.AddDays(-2), EndsAt = start.AddDays(-2).AddHours(1) });
        var pastEvent = await past.Content.ReadFromJsonAsync<EventResponse>();
        Assert.IsNotNull(pastEvent);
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
        using var demoted = await client.PutAsJsonAsync(membershipRoute,
            new { Name = "Practice test member", Role = "MEMBER" });
        Assert.AreEqual(HttpStatusCode.OK, demoted.StatusCode);
        using var forbidden = await client.PutAsJsonAsync($"{eventRoute}/editor", update with { Expected = update.Event });
        Assert.AreEqual(HttpStatusCode.Forbidden, forbidden.StatusCode);
    }

    /// <summary>Checks the editor and direct database writes against Pastoral leadership.</summary>
    private static async Task VerifyThursdayEligibilityAsync(HttpClient client, SchedulingDbContext database)
    {
        const string pastoralEvents = "/teams/pastoral/events";
        await database.Database.ExecuteSqlRawAsync("""
            INSERT INTO teams ("Id", "Name") VALUES ('pastoral', 'Pastoral') ON CONFLICT ("Id") DO NOTHING
            """);

        var leaderId = Guid.NewGuid().ToString();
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
        var updateError = await Assert.ThrowsExactlyAsync<PostgresException>(() =>
            database.Database.ExecuteSqlInterpolatedAsync(
                $"""UPDATE events SET "Title" = {alternateTitle} WHERE "Id" = {ordinaryEvent.Id}"""));
        Assert.AreEqual(PostgresErrorCodes.InsufficientPrivilege, updateError.SqlState);

        var newId = Guid.NewGuid().ToString("N");
        var insertError = await Assert.ThrowsExactlyAsync<PostgresException>(() =>
            database.Database.ExecuteSqlInterpolatedAsync($"""
                INSERT INTO events ("Id", "TeamId", "Title", "StartsAt", "EndsAt", "StartOffsetMinutes",
                                    "EndOffsetMinutes", "TimeZoneId", "Status")
                VALUES ({newId}, 'pastoral', {request.Title}, {start}, {start.AddHours(1)}, 0, 0, 'UTC', 'DRAFT')
                """));
        Assert.AreEqual(PostgresErrorCodes.InsufficientPrivilege, insertError.SqlState);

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
