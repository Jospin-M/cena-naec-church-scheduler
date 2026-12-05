using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public sealed record AssignmentDetails(
    string Id, string PositionId, string PositionName, string? MemberId, string? MemberName, string Response);
public sealed record MemberScheduleEntry(Event Event, AssignmentDetails Assignment);

public interface ISchedulingQueries
{
    Task<IReadOnlyList<AssignmentDetails>?> ListAssignmentsAsync(string teamId, string eventId, CancellationToken ct);
    Task<IReadOnlyList<MemberScheduleEntry>> ListMemberScheduleAsync(string memberId, CancellationToken ct);
}
