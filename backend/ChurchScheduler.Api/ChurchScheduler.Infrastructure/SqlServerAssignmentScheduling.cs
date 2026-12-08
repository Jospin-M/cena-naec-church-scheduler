using ChurchScheduler.Application;
using ChurchScheduler.Domain;
using Microsoft.EntityFrameworkCore;

namespace ChurchScheduler.Infrastructure;

public sealed class SqlServerAssignmentScheduling(SchedulingDbContext database) : IAssignmentScheduling
{
    /// <summary>Checks the team's position and membership references before inserting a pending assignment.</summary>
    public async Task<(SchedulingResult Result, ManualAssignment Assignment)> CreateAsync(
        string teamId, string eventId, string positionId, string? memberId, CancellationToken ct)
    {
        var assignment = new ManualAssignment(Guid.NewGuid().ToString("N"), teamId, eventId, positionId, memberId);
        var result = await SaveAsync(teamId, eventId, async _ =>
        {
            if (!await database.Set<TeamPosition>().AnyAsync(
                    position => position.TeamId == teamId && position.Id == positionId, ct)
                || !await IsMemberAsync(teamId, memberId, ct))
            {
                return SchedulingResult.Missing;
            }

            database.Add(assignment);
            return SchedulingResult.Saved;
        }, ct);
        return (result, assignment);
    }

    /// <summary>Updates the assignee within the event transaction after validating team membership.</summary>
    public Task<SchedulingResult> ReassignAsync(
        string teamId, string eventId, string id, string? memberId, CancellationToken ct) =>
        SaveAsync(teamId, eventId, async _ =>
        {
            var assignment = await FindAsync(teamId, eventId, id, ct);
            if (assignment is null || !await IsMemberAsync(teamId, memberId, ct))
            {
                return SchedulingResult.Missing;
            }

            assignment.Reassign(memberId);
            return SchedulingResult.Saved;
        }, ct);

    /// <summary>Checks event publication and the current assignee before recording a response.</summary>
    public Task<SchedulingResult> RespondAsync(
        string teamId, string eventId, string id, string memberId, string response, CancellationToken ct) =>
        SaveAsync(teamId, eventId, async status =>
        {
            var assignment = await FindAsync(teamId, eventId, id, ct);
            if (assignment is null)
            {
                return SchedulingResult.Missing;
            }

            return status == Event.EventStatus.PUBLISHED && assignment.TryRespond(memberId, response)
                ? SchedulingResult.Saved
                : SchedulingResult.Conflict;
        }, ct);

    /// <summary>Serializes assignment changes on the event row and commits only successful writes.</summary>
    private async Task<SchedulingResult> SaveAsync(
        string teamId, string eventId, Func<Event.EventStatus, Task<SchedulingResult>> change, CancellationToken ct)
    {
        await using var transaction = await database.Database.BeginTransactionAsync(ct);
        var status = await SqlServerTeamScheduling.LockEventAsync(database, teamId, eventId, ct);
        if (status is null)
        {
            return SchedulingResult.Missing;
        }

        if (status == Event.EventStatus.CANCELLED)
        {
            return SchedulingResult.Conflict;
        }

        var result = await change(status.Value);
        if (result == SchedulingResult.Saved)
        {
            await database.SaveChangesAsync(ct);
            await transaction.CommitAsync(ct);
        }

        return result;
    }

    /// <summary>Finds a tracked assignment using its team, event, and assignment IDs.</summary>
    private Task<ManualAssignment?> FindAsync(string teamId, string eventId, string id, CancellationToken ct) =>
        database.Set<ManualAssignment>().SingleOrDefaultAsync(
            row => row.TeamId == teamId && row.EventId == eventId && row.Id == id, ct);

    /// <summary>Checks the assignee's team membership and accepts a null assignee for an unfilled slot.</summary>
    private Task<bool> IsMemberAsync(string teamId, string? memberId, CancellationToken ct) =>
        memberId is null ? Task.FromResult(true) : database.Set<TeamMember>()
            .AnyAsync(member => member.TeamId == teamId && member.MemberId == memberId, ct);
}
