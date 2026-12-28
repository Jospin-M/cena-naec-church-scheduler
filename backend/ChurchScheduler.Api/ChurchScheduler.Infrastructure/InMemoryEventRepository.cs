using System.Collections.Concurrent;
using ChurchScheduler.Application;
using ChurchScheduler.Domain;

namespace ChurchScheduler.Infrastructure;

public sealed class InMemoryEventRepository : IEventRepository
{
    private readonly ConcurrentDictionary<string, Event> events = new(StringComparer.Ordinal);

    /// <summary>Inserts an event into the in-memory store.</summary>
    public Task AddAsync(Event scheduledEvent, CancellationToken cancellationToken)
    {
        ArgumentNullException.ThrowIfNull(scheduledEvent);
        cancellationToken.ThrowIfCancellationRequested();

        if (!events.TryAdd(scheduledEvent.Id, scheduledEvent))
        {
            throw new InvalidOperationException($"An event with ID '{scheduledEvent.Id}' already exists.");
        }

        return Task.CompletedTask;
    }

    /// <summary>Looks up an event in the in-memory store by ID.</summary>
    public Task<Event?> GetAsync(string id, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        return Task.FromResult(events.GetValueOrDefault(id));
    }

    /// <summary>Filters an in-memory event snapshot by team and cutoff and sorts it by start time and ID.</summary>
    public Task<IReadOnlyList<Event>> ListForTeamAsync(string teamId, CancellationToken cancellationToken, DateTimeOffset? startsAtOrAfter = null)
    {
        cancellationToken.ThrowIfCancellationRequested();
        IReadOnlyList<Event> snapshot = events.Values
            .Where(item => item.TeamId == teamId && (startsAtOrAfter is null || item.StartsAt >= startsAtOrAfter))
            .OrderBy(item => item.StartsAt)
            .ThenBy(item => item.Id, StringComparer.Ordinal)
            .ToArray();
        return Task.FromResult(snapshot);
    }

    /// <summary>Atomically replaces the event if the stored instance still matches the supplied snapshot.</summary>
    public Task<bool> TryUpdateAsync(Event current, Event replacement, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        return Task.FromResult(events.TryUpdate(replacement.Id, replacement, current));
    }

    /// <summary>Checks team, start time, and snapshot identity before removing the event.</summary>
    public Task<SchedulingResult> DeleteUpcomingAsync(
        string teamId, string eventId, DateTimeOffset cutoff, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        if (!events.TryGetValue(eventId, out var current) || current.TeamId != teamId)
        {
            return Task.FromResult(SchedulingResult.Missing);
        }

        var deleted = current.Status != Event.EventStatus.CANCELLED && current.StartsAt >= cutoff
            && events.TryRemove(new KeyValuePair<string, Event>(eventId, current));
        return Task.FromResult(deleted ? SchedulingResult.Saved : SchedulingResult.Conflict);
    }
}
