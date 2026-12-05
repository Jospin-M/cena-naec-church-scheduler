using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public sealed class ChangeEventStatus(GetEvent getEvent, IEventRepository events)
{
    /// <summary>Applies an allowed state transition to an event scoped to its team and rejects concurrent changes.</summary>
    public async Task<UpdateEventResult> ExecuteAsync(
        string teamId, string eventId, Event.EventStatus status, CancellationToken cancellationToken)
    {
        var current = await getEvent.ExecuteAsync(teamId, eventId, cancellationToken);
        if (current is null)
        {
            return new(null, Conflict: false);
        }

        var replacement = current.TransitionTo(status);
        if (replacement is null)
        {
            return new(null, Conflict: true);
        }

        return await events.TryUpdateAsync(current, replacement, cancellationToken)
            ? new(replacement, Conflict: false)
            : new(null, Conflict: true);
    }
}
