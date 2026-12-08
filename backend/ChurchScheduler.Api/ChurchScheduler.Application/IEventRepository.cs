using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public interface IEventRepository
{
    /// <summary>
    /// Stores a new event. Implementations must observe cancellation before storing it.
    /// </summary>
    Task AddAsync(Event scheduledEvent, CancellationToken cancellationToken);
    /// <summary>Returns the event with the specified ID, or null when it is missing.</summary>
    Task<Event?> GetAsync(string id, CancellationToken cancellationToken);
    /// <summary>Returns team events ordered by start time and ID, with an optional inclusive start-time cutoff.</summary>
    Task<IReadOnlyList<Event>> ListForTeamAsync(string teamId, CancellationToken cancellationToken, DateTimeOffset? startsAtOrAfter = null);
    /// <summary>Replaces the current event snapshot and returns false if it is no longer current.</summary>
    Task<bool> TryUpdateAsync(Event current, Event replacement, CancellationToken cancellationToken);
    /// <summary>Atomically deletes an upcoming team event and its dependent records.</summary>
    Task<SchedulingResult> DeleteUpcomingAsync(string teamId, string eventId, DateTimeOffset cutoff, CancellationToken cancellationToken);
}
