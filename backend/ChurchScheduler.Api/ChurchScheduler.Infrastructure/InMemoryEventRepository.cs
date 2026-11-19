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
}
