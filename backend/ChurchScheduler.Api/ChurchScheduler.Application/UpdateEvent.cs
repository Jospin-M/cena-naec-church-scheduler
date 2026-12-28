using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public sealed class UpdateEvent(GetEvent getEvent, IEventRepository events, TimeProvider clock)
{
    /// <summary>Replaces editable fields while rejecting cancelled events and concurrent changes.</summary>
    public async Task<UpdateEventResult> ExecuteAsync(
        string teamId, string eventId, string title, DateTimeOffset startsAt, DateTimeOffset endsAt,
        TimeZoneInfo timeZone, string? description, string? location, CancellationToken cancellationToken)
    {
        var current = await getEvent.ExecuteAsync(teamId, eventId, cancellationToken);
        if (current is null)
        {
            return new UpdateEventResult(null, Conflict: false);
        }

        if (!EventSchedule.IsAllowed(startsAt, endsAt, timeZone, clock.GetUtcNow(), current))
        {
            return new UpdateEventResult(null, Conflict: false, DateInPast: true);
        }

        if (current.Status == Event.EventStatus.CANCELLED)
        {
            return new UpdateEventResult(null, Conflict: true);
        }

        var replacement = new Event(
            current.Id, current.TeamId, title, startsAt, endsAt, timeZone, current.Status, description, location);
        var updated = await events.TryUpdateAsync(current, replacement, cancellationToken);
        return new UpdateEventResult(updated ? replacement : null, Conflict: !updated);
    }
}

public sealed record UpdateEventResult(Event? Event, bool Conflict, bool DateInPast = false);
