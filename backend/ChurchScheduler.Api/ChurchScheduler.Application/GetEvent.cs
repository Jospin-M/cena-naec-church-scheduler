using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public sealed class GetEvent(IEventRepository events)
{
    public async Task<Event?> ExecuteAsync(string teamId, string eventId, CancellationToken cancellationToken)
    {
        var scheduledEvent = await events.GetAsync(eventId, cancellationToken);
        return scheduledEvent?.TeamId == teamId ? scheduledEvent : null;
    }
}
