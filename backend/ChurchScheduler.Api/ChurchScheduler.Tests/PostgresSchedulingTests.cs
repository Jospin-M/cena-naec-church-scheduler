using System.Net;
using System.Net.Http.Json;
using ChurchScheduler.Api;
using ChurchScheduler.Application;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using ChurchScheduler.Infrastructure;

namespace ChurchScheduler.Tests;

[TestClass]
public sealed class PostgresSchedulingTests
{
    [TestMethod]
    public async Task MigrationPersistsEventsAcrossHostsAndRejectsConflictingWrites()
    {
        var connection = Environment.GetEnvironmentVariable("CENA_POSTGRES_TEST_CONNECTION");
        if (string.IsNullOrWhiteSpace(connection))
        {
            Assert.Inconclusive("Set CENA_POSTGRES_TEST_CONNECTION to a disposable PostgreSQL database.");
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
            await scope.ServiceProvider.GetRequiredService<SchedulingDbContext>().Database.MigrateAsync();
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

        WebApplicationFactory<Program> CreateHost() => factory.WithWebHostBuilder(builder =>
            builder.ConfigureAppConfiguration((_, config) => config.AddInMemoryCollection(
                new Dictionary<string, string?> { ["ConnectionStrings:Scheduling"] = connection })));
    }

    private static WebApplicationFactoryClientOptions ClientOptions() =>
        new() { BaseAddress = new Uri("https://localhost") };
}
