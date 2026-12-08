using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

/// <summary>Checks event dates against today in the event's own time zone.</summary>
public static class EventSchedule
{
    /// <summary>Allows past dates only when an existing schedule is carried forward unchanged.</summary>
    public static bool IsAllowed(
        DateTimeOffset startsAt, DateTimeOffset endsAt, TimeZoneInfo timeZone, DateTimeOffset now, Event? current = null) =>
        TimeZoneInfo.ConvertTime(startsAt, timeZone).Date >= TimeZoneInfo.ConvertTime(now, timeZone).Date
        || (current is not null && startsAt == current.StartsAt && endsAt == current.EndsAt
            && timeZone.Id == current.TimeZone.Id);
}
