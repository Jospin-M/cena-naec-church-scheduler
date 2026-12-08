using System.Net;
using ChurchScheduler.Application;
using ChurchScheduler.Domain;
using ChurchScheduler.Infrastructure;
using Microsoft.AspNetCore.TestHost;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.DependencyInjection.Extensions;
using System.Net.Http.Json;
using ChurchScheduler.Api;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.VisualStudio.TestTools.UnitTesting;

namespace ChurchScheduler.Tests;

[TestClass]
public sealed class SchedulingApiTests
{
    private const string EventsRoute = "/teams/ushers/events";
    private static readonly DateTimeOffset Start = new(2026, 11, 22, 9, 0, 0, TimeSpan.FromHours(-7));

    /// <summary>Verifies the basic event workflow across multiple API requests.</summary>
    [TestMethod]
    public async Task CanCreateReadListAndUpdateAnEventAcrossRequests()
    {
        await using var host = new WebApplicationFactory<Program>();
        using var client = CreateClient(host);
        await CreateTeamAsync(client);

        using var created = await client.PostAsJsonAsync(EventsRoute, EventRequest());
        Assert.AreEqual(HttpStatusCode.Created, created.StatusCode);
        var location = created.Headers.Location;
        Assert.IsNotNull(location);
        var saved = await client.GetFromJsonAsync<EventResponse>(location);
        Assert.IsNotNull(saved);
        Assert.AreEqual("DRAFT", saved.Status);
        Assert.AreEqual("ushers", saved.TeamId);

        var listed = await client.GetFromJsonAsync<EventResponse[]>(EventsRoute);
        Assert.IsNotNull(listed);
        CollectionAssert.AreEqual(new[] { saved.Id }, listed.Select(item => item.Id).ToArray());

        using var updated = await client.PutAsJsonAsync(location, EventRequest() with { Title = "Updated service" });
        Assert.AreEqual(HttpStatusCode.OK, updated.StatusCode);
        var replacement = await client.GetFromJsonAsync<EventResponse>(location);
        Assert.IsNotNull(replacement);
        Assert.AreEqual(saved.Id, replacement.Id);
        Assert.AreEqual("Updated service", replacement.Title);
    }

    /// <summary>Checks today in the event zone and prevents rescheduling into an earlier local date.</summary>
    [TestMethod]
    public async Task EventWritesRejectPastLocalDates()
    {
        await using var host = new WebApplicationFactory<Program>();
        var clock = new MutableClock(Start.ToUniversalTime().AddHours(11));
        using var client = CreateClient(host, clock);
        await CreateTeamAsync(client);

        var today = EventRequest();
        var yesterday = today with { StartsAt = Start.AddDays(-1), EndsAt = Start.AddDays(-1).AddHours(1) };
        using var invalid = await client.PostAsJsonAsync(EventsRoute, yesterday);
        Assert.AreEqual(HttpStatusCode.BadRequest, invalid.StatusCode);
        using var invalidEditor = await client.PostAsJsonAsync($"{EventsRoute}/editor", new { Event = yesterday });
        Assert.AreEqual(HttpStatusCode.BadRequest, invalidEditor.StatusCode);

        using var created = await client.PostAsJsonAsync(EventsRoute, today);
        Assert.AreEqual(HttpStatusCode.Created, created.StatusCode);
        var route = created.Headers.Location;
        Assert.IsNotNull(route);
        using var rescheduled = await client.PutAsJsonAsync(route, yesterday);
        Assert.AreEqual(HttpStatusCode.BadRequest, rescheduled.StatusCode);
        using var staleEditor = await client.PutAsJsonAsync($"{route}/editor", new
        {
            Event = yesterday,
            Expected = today,
            ExpectedStatus = "DRAFT"
        });
        Assert.AreEqual(HttpStatusCode.BadRequest, staleEditor.StatusCode);

        clock.Now = clock.Now.AddDays(1);
        using var notesOnly = await client.PutAsJsonAsync(route, today with { Description = "Historical notes" });
        Assert.AreEqual(HttpStatusCode.OK, notesOnly.StatusCode);
    }

    /// <summary>Verifies that an invalid event payload is rejected before writing.</summary>
    [TestMethod]
    public async Task InvalidEventReturnsBadRequestAndDoesNotWrite()
    {
        await using var host = new WebApplicationFactory<Program>();
        using var client = CreateClient(host);
        await CreateTeamAsync(client);

        using var invalid = await client.PostAsJsonAsync(EventsRoute, EventRequest() with { EndsAt = Start });
        Assert.AreEqual(HttpStatusCode.BadRequest, invalid.StatusCode);
        var listed = await client.GetFromJsonAsync<EventResponse[]>(EventsRoute);
        Assert.IsNotNull(listed);
        Assert.IsEmpty(listed);
    }

    /// <summary>Verifies that the API distinguishes missing teams from duplicate team IDs.</summary>
    [TestMethod]
    public async Task MissingTeamAndDuplicateTeamReturnDifferentStatuses()
    {
        await using var host = new WebApplicationFactory<Program>();
        using var client = CreateClient(host);

        using var missing = await client.PostAsJsonAsync(EventsRoute, EventRequest());
        Assert.AreEqual(HttpStatusCode.NotFound, missing.StatusCode);

        await CreateTeamAsync(client);
        using var duplicate = await client.PostAsJsonAsync("/teams", new CreateTeamRequest("ushers", "Ushers"));
        Assert.AreEqual(HttpStatusCode.Conflict, duplicate.StatusCode);
    }

    /// <summary>Verifies that the in-memory test repositories are isolated between hosts.</summary>
    [TestMethod]
    public async Task ANewHostStartsWithEmptyStorage()
    {
        await using (var firstHost = new WebApplicationFactory<Program>())
        {
            using var firstClient = CreateClient(firstHost);
            await CreateTeamAsync(firstClient);
            using var created = await firstClient.PostAsJsonAsync(EventsRoute, EventRequest());
            Assert.AreEqual(HttpStatusCode.Created, created.StatusCode);
        }

        await using var restarted = new WebApplicationFactory<Program>();
        using var client = CreateClient(restarted);
        var teams = await client.GetFromJsonAsync<TeamResponse[]>("/teams");
        Assert.IsNotNull(teams);
        Assert.IsEmpty(teams);
        await CreateTeamAsync(client);

        var events = await client.GetFromJsonAsync<EventResponse[]>(EventsRoute);
        Assert.IsNotNull(events);
        Assert.IsEmpty(events);
    }

    /// <summary>Verifies that event writes require explicit timestamp offsets.</summary>
    [TestMethod]
    public async Task TimestampWithoutOffsetReturnsBadRequest()
    {
        await using var host = new WebApplicationFactory<Program>();
        using var client = CreateClient(host);
        await CreateTeamAsync(client);

        var request = new
        {
            Title = "Service",
            StartsAt = "2026-11-22T09:00:00",
            EndsAt = Start.AddHours(1),
            TimeZoneId = "America/Edmonton"
        };
        using var invalid = await client.PostAsJsonAsync(EventsRoute, request);
        Assert.AreEqual(HttpStatusCode.BadRequest, invalid.StatusCode);
    }


    /// <summary>Creates an HTTPS test client with isolated in-memory repository bindings.</summary>
    private static HttpClient CreateClient(WebApplicationFactory<Program> host, TimeProvider? clock = null) =>
        host.WithWebHostBuilder(builder => builder.ConfigureTestServices(services =>
        {
            services.RemoveAll<TimeProvider>();
            services.AddSingleton<TimeProvider>(clock ?? new MutableClock(Start));
            services.RemoveAll<ITeamRepository>();
            services.RemoveAll<IEventRepository>();
            services.RemoveAll<IEventEditor>();
            services.AddSingleton<IEventEditor, UnexpectedEditorWrite>();
            services.AddSingleton<ITeamRepository, InMemoryTeamRepository>();
            services.AddSingleton<IEventRepository, InMemoryEventRepository>();
        })).CreateClient(new WebApplicationFactoryClientOptions { BaseAddress = new Uri("https://localhost") });

    /// <summary>Creates the test team and checks that the API reports success.</summary>
    private static async Task CreateTeamAsync(HttpClient client)
    {
        using var created = await client.PostAsJsonAsync("/teams", new CreateTeamRequest("ushers", "Ushers"));
        Assert.AreEqual(HttpStatusCode.Created, created.StatusCode);
    }

    /// <summary>Builds a valid event payload for the shared test team.</summary>
    private static EventWriteRequest EventRequest() =>
        new("Service", Start, Start.AddHours(1), "America/Edmonton");

    private sealed class UnexpectedEditorWrite : IEventEditor
    {
        public Task<(SchedulingResult Result, Event? Event)> SaveAsync(
            Event? expected, Event replacement, IReadOnlyList<EditorAssignment> selections, string? editorUserId,
            CancellationToken ct) => throw new AssertFailedException("An invalid editor request reached persistence.");
    }

    private sealed class MutableClock(DateTimeOffset now) : TimeProvider
    {
        internal DateTimeOffset Now { get; set; } = now;
        public override DateTimeOffset GetUtcNow() => Now;
    }
}
