using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public sealed record AssignmentDetails(
    string Id, string PositionId, string PositionName, string? MemberId, string? MemberName, string Response);
public sealed record MemberScheduleEntry(Event Event, AssignmentDetails Assignment);

public interface ISchedulingQueries
{
    /// <summary>Returns event slots with position and assignee details, or null when the event is missing.</summary>
    Task<IReadOnlyList<AssignmentDetails>?> ListAssignmentsAsync(string teamId, string eventId, CancellationToken ct);
    /// <summary>Returns the member's assignments on published events across teams, ordered by start time.</summary>
    Task<IReadOnlyList<MemberScheduleEntry>> ListMemberScheduleAsync(string memberId, CancellationToken ct);
    Task<IReadOnlyList<MemberScheduleEntry>> ListOwnScheduleAsync(Guid userId, CancellationToken ct);
}
