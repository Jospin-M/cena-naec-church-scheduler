using ChurchScheduler.Domain;

namespace ChurchScheduler.Api;

public sealed record EventResponse(
    string Id, string TeamId, string Title, DateTimeOffset StartsAt, DateTimeOffset EndsAt,
    string TimeZoneId, string Status, string? Description, string? Location)
{
    internal static EventResponse From(Event scheduledEvent) => new(
        scheduledEvent.Id, scheduledEvent.TeamId, scheduledEvent.Title,
        scheduledEvent.StartsAt, scheduledEvent.EndsAt, scheduledEvent.TimeZone.Id,
        scheduledEvent.Status.ToString(), scheduledEvent.Description, scheduledEvent.Location);
}
