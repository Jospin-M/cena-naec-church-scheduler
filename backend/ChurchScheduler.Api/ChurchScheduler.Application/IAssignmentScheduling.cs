using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public interface IAssignmentScheduling
{
    Task<(SchedulingResult Result, ManualAssignment Assignment)> CreateAsync(
        string teamId, string eventId, string positionId, string? memberId, CancellationToken ct);
    Task<SchedulingResult> ReassignAsync(
        string teamId, string eventId, string id, string? memberId, CancellationToken ct);
    Task<SchedulingResult> RespondAsync(
        string teamId, string eventId, string id, string memberId, string response, CancellationToken ct);
}
