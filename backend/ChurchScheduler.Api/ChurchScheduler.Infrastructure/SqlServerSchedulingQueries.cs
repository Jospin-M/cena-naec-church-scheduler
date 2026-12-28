using ChurchScheduler.Application;
using ChurchScheduler.Domain;
using Microsoft.EntityFrameworkCore;

namespace ChurchScheduler.Infrastructure;

public sealed class SqlServerSchedulingQueries(SchedulingDbContext database) : ISchedulingQueries
{
    /// <summary>Projects the event's slots with position and optional assignee details.</summary>
    public async Task<IReadOnlyList<AssignmentDetails>?> ListAssignmentsAsync(
        string teamId, string eventId, CancellationToken ct)
    {
        if (!await database.Events.AnyAsync(row => row.TeamId == teamId && row.Id == eventId, ct))
        {
            return null;
        }

        return await (from item in AssignmentRows()
                      where item.Assignment.TeamId == teamId && item.Assignment.EventId == eventId
                      orderby item.Position.Name, item.Assignment.Id
                      select new AssignmentDetails(item.Assignment.Id, item.Position.Id, item.Position.Name,
                          item.Assignment.MemberId, item.Member == null ? null : item.Member.Name,
                          item.Assignment.Response)).ToListAsync(ct);
    }

    /// <summary>Projects the member's assignments on published events across teams in schedule order.</summary>
    public Task<IReadOnlyList<MemberScheduleEntry>> ListMemberScheduleAsync(string memberId, CancellationToken ct) =>
        ListScheduleAsync(AssignmentRows().Where(item => item.Assignment.MemberId == memberId), ct);

    public Task<IReadOnlyList<MemberScheduleEntry>> ListOwnScheduleAsync(Guid userId, CancellationToken ct) =>
        ListScheduleAsync(AssignmentRows().Where(item => database.Set<TeamUser>().Any(link =>
            link.UserId == userId && link.TeamId == item.Assignment.TeamId
            && link.MemberId == item.Assignment.MemberId)), ct);

    private async Task<IReadOnlyList<MemberScheduleEntry>> ListScheduleAsync(
        IQueryable<AssignmentRow> assignments, CancellationToken ct)
    {
        var rows = await (from item in assignments
                          join scheduledEvent in database.Events.AsNoTracking()
                              on new { item.Assignment.TeamId, Id = item.Assignment.EventId }
                              equals new { scheduledEvent.TeamId, scheduledEvent.Id }
                          where scheduledEvent.Status == Event.EventStatus.PUBLISHED
                          orderby scheduledEvent.StartsAt, scheduledEvent.Id, item.Assignment.Id
                          select new
                          {
                              Event = scheduledEvent,
                              Assignment = new AssignmentDetails(item.Assignment.Id, item.Position.Id, item.Position.Name,
                                  item.Assignment.MemberId, item.Member == null ? null : item.Member.Name,
                                  item.Assignment.Response)
                          }).ToListAsync(ct);
        return rows.Select(row => new MemberScheduleEntry(row.Event.ToDomain(), row.Assignment)).ToArray();
    }

    /// <summary>Builds the shared SQL join for positions and optional assignees.</summary>
    private IQueryable<AssignmentRow> AssignmentRows() =>
        from assignment in database.Set<ManualAssignment>().AsNoTracking()
        join position in database.Set<TeamPosition>()
            on new { assignment.TeamId, Id = assignment.PositionId } equals new { position.TeamId, position.Id }
        join member in database.Set<TeamMember>()
            on new { assignment.TeamId, assignment.MemberId }
            equals new { member.TeamId, MemberId = (string?)member.MemberId } into assignees
        from member in assignees.DefaultIfEmpty()
        select new AssignmentRow { Assignment = assignment, Position = position, Member = member };

    private sealed class AssignmentRow
    {
        public required ManualAssignment Assignment { get; init; }
        public required TeamPosition Position { get; init; }
        public TeamMember? Member { get; init; }
    }
}
