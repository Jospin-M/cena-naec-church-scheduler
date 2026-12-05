using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

/// <summary>One editor change to a new or existing assignment slot.</summary>
public sealed record EditorAssignment(string PositionId, string? SlotId, string? PreviousUserId, string? UserId);

/// <summary>Saves the event and assignment edits in a single transaction.</summary>
public interface IEventEditor
{
    /// <summary>Commits all edits together if the baseline and team references are still valid.</summary>
    Task<(SchedulingResult Result, Event? Event)> SaveAsync(
        Event? expected, Event replacement, IReadOnlyList<EditorAssignment> selections, CancellationToken ct);
}
