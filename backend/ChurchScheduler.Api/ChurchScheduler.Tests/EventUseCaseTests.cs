using ChurchScheduler.Application;
using ChurchScheduler.Domain;
using ChurchScheduler.Infrastructure;
using Microsoft.VisualStudio.TestTools.UnitTesting;

namespace ChurchScheduler.Tests;

[TestClass]
public sealed class EventUseCaseTests
{
    private static readonly DateTimeOffset Now = new(2026, 11, 22, 16, 0, 0, TimeSpan.Zero);

    [TestMethod]
    public async Task CreateStoresDraftWithServerGeneratedId()
    {
        var teams = new InMemoryTeamRepository();
        var events = new InMemoryEventRepository();
        await teams.TryAddAsync(new Team("ushers", "Ushers"), CancellationToken.None);

        var created = await CreateAsync(new CreateEvent(teams, events), "ushers", Now);

        Assert.IsNotNull(created);
        Assert.IsTrue(Guid.TryParse(created.Id, out _));
        Assert.AreEqual(Event.EventStatus.DRAFT, created.Status);
        Assert.AreEqual(created, await events.GetAsync(created.Id, CancellationToken.None));
    }

    [TestMethod]
    public async Task CreateDoesNotStoreEventForMissingTeam()
    {
        var events = new InMemoryEventRepository();
        var createEvent = new CreateEvent(new InMemoryTeamRepository(), events);

        Assert.IsNull(await CreateAsync(createEvent, "missing", Now));
        Assert.IsEmpty(await events.ListForTeamAsync("missing", CancellationToken.None));
    }

    [TestMethod]
    public async Task ListUpcomingExcludesPastEventsAndOrdersRemainingEvents()
    {
        var teams = new InMemoryTeamRepository();
        var events = new InMemoryEventRepository();
        await teams.TryAddAsync(new Team("ushers", "Ushers"), CancellationToken.None);
        var createEvent = new CreateEvent(teams, events);
        await CreateAsync(createEvent, "ushers", Now.AddDays(2));
        await CreateAsync(createEvent, "ushers", Now.AddDays(-1));
        await CreateAsync(createEvent, "ushers", Now.AddDays(1));

        var listed = await new ListTeamEvents(teams, events, new FixedClock())
            .ExecuteAsync("ushers", upcoming: true, CancellationToken.None);

        Assert.IsNotNull(listed);
        CollectionAssert.AreEqual(
            new[] { Now.AddDays(1), Now.AddDays(2) },
            listed.Select(item => item.StartsAt).ToArray());
    }

    private static Task<Event?> CreateAsync(CreateEvent createEvent, string teamId, DateTimeOffset start) =>
        createEvent.ExecuteAsync(teamId, "Service", start, start.AddHours(1),
            TimeZoneInfo.Utc, null, null, CancellationToken.None);

    private sealed class FixedClock : TimeProvider
    {
        public override DateTimeOffset GetUtcNow() => Now;
    }
}
