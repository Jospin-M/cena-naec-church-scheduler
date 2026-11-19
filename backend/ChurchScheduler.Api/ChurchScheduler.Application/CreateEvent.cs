using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public sealed class CreateEvent(ITeamRepository teams, IEventRepository events)
{
    public async Task<Event?> ExecuteAsync(
        string teamId, string title, DateTimeOffset startsAt, DateTimeOffset endsAt,
        TimeZoneInfo timeZone, string? description, string? location, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        if (await teams.GetAsync(teamId, cancellationToken) is null)
        {
            return null;
        }

        var scheduledEvent = new Event(
            Guid.NewGuid().ToString(), teamId, title, startsAt, endsAt,
            timeZone, Event.EventStatus.DRAFT, description, location);

        await events.AddAsync(scheduledEvent, cancellationToken);
        return scheduledEvent;
    }
}
