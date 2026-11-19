using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public sealed class CreateEvent(IEventRepository events)
{
    public async Task<Event> ExecuteAsync(
        string teamId, string title, DateTimeOffset startsAt, DateTimeOffset endsAt,
        TimeZoneInfo timeZone, string? description, string? location, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        var scheduledEvent = new Event(
            Guid.NewGuid().ToString(), teamId, title, startsAt, endsAt,
            timeZone, Event.EventStatus.DRAFT, description, location);

        await events.AddAsync(scheduledEvent, cancellationToken);
        return scheduledEvent;
    }
}
