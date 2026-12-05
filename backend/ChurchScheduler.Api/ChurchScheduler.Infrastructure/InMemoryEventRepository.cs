using System.Collections.Concurrent;
using ChurchScheduler.Application;
using ChurchScheduler.Domain;

namespace ChurchScheduler.Infrastructure;

public sealed class InMemoryEventRepository : IEventRepository
{
    private readonly ConcurrentDictionary<string, Event> events = new(StringComparer.Ordinal);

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

    public Task<Event?> GetAsync(string id, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        return Task.FromResult(events.GetValueOrDefault(id));
    }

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

    public Task<bool> TryUpdateAsync(Event current, Event replacement, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        return Task.FromResult(events.TryUpdate(replacement.Id, replacement, current));
    }
}
