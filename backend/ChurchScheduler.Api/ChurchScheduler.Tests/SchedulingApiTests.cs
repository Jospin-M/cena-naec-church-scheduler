using System.Net;
using ChurchScheduler.Application;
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

    [TestMethod]
    /// <summary>Verifies the basic event workflow across multiple API requests.</summary>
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

    [TestMethod]
    /// <summary>Verifies that an invalid event payload is rejected before writing.</summary>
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

    [TestMethod]
    /// <summary>Verifies that the API distinguishes missing teams from duplicate team IDs.</summary>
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

    [TestMethod]
    /// <summary>Verifies that the in-memory test repositories are isolated between hosts.</summary>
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

    [TestMethod]
    /// <summary>Verifies that event writes require explicit timestamp offsets.</summary>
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
    private static HttpClient CreateClient(WebApplicationFactory<Program> host) =>
        host.WithWebHostBuilder(builder => builder.ConfigureTestServices(services =>
        {
            services.RemoveAll<ITeamRepository>();
            services.RemoveAll<IEventRepository>();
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
}
