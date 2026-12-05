using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public interface IAssignmentScheduling
{
    /// <summary>Creates a pending assignment slot for a team position with an optional assignee.</summary>
    Task<(SchedulingResult Result, ManualAssignment Assignment)> CreateAsync(
        string teamId, string eventId, string positionId, string? memberId, CancellationToken ct);
    /// <summary>Changes or clears the assignee on a slot scoped to the team and event.</summary>
    Task<SchedulingResult> ReassignAsync(
        string teamId, string eventId, string id, string? memberId, CancellationToken ct);
    /// <summary>Records the current assignee's response on a published event.</summary>
    Task<SchedulingResult> RespondAsync(
        string teamId, string eventId, string id, string memberId, string response, CancellationToken ct);
}
