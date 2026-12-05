using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public interface IEventRepository
{
    /// <summary>
    /// Stores a new event. Implementations must observe cancellation before storing it.
    /// </summary>
    Task AddAsync(Event scheduledEvent, CancellationToken cancellationToken);
    Task<Event?> GetAsync(string id, CancellationToken cancellationToken);
    Task<IReadOnlyList<Event>> ListForTeamAsync(string teamId, CancellationToken cancellationToken, DateTimeOffset? startsAtOrAfter = null);
    Task<bool> TryUpdateAsync(Event current, Event replacement, CancellationToken cancellationToken);
}
