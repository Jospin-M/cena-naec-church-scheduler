using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public interface IEventRepository
{
    /// <summary>
    /// Stores a new event. Implementations must observe cancellation before storing it.
    /// </summary>
    Task AddAsync(Event scheduledEvent, CancellationToken cancellationToken);
}
