using ChurchScheduler.Application;
using ChurchScheduler.Domain;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Logging;

namespace ChurchScheduler.Infrastructure;

/// <summary>Coordinates transactional saves from the mobile event editor.</summary>
public sealed class SqlServerEventEditor(SchedulingDbContext database, ILogger<SqlServerEventEditor> logger) : IEventEditor
{
    /// <inheritdoc />
    public async Task<(SchedulingResult Result, Event? Event)> SaveAsync(
        Event? expected, Event replacement, IReadOnlyList<EditorAssignment> selections, string? editorUserId,
        CancellationToken ct)
    {
        await using var transaction = await database.Database.BeginTransactionAsync(ct);
        if (PracticeEventType.Matches(replacement.Title) &&
            (replacement.TeamId != PracticeEventType.TeamId || editorUserId is null ||
             !await LockLeadershipAsync(replacement.TeamId, editorUserId, ct)))
        {
            return (SchedulingResult.Forbidden, null);
        }

        if (ThursdayEventType.Matches(replacement.Title) &&
            (editorUserId is null || replacement.TeamId != "pastoral" || !await LockLeadershipAsync(replacement.TeamId, editorUserId, ct)))
        {
            return (SchedulingResult.Forbidden, null);
        }

        if (expected is null)
        {
            if (!await database.Teams.AnyAsync(team => team.Id == replacement.TeamId, ct))
            {
                return (SchedulingResult.Missing, null);
            }

            database.Events.Add(EventRow.FromDomain(replacement));
        }
        else
        {
            var status = await SqlServerTeamScheduling.LockEventAsync(database, expected.TeamId, expected.Id, ct);
            if (status is null)
            {
                return (SchedulingResult.Missing, null);
            }

            if (status == Event.EventStatus.CANCELLED)
            {
                logger.LogInformation("Event editor save rejected because the event is cancelled.");
                return (SchedulingResult.Conflict, null);
            }

            var row = await database.Events.SingleAsync(item => item.Id == expected.Id, ct);
            if (!Matches(row.ToDomain(), expected))
            {
                logger.LogInformation("Event editor save rejected because its original snapshot differs from the stored event.");
                return (SchedulingResult.Conflict, null);
            }

            database.Entry(row).CurrentValues.SetValues(EventRow.FromDomain(replacement));
            database.Entry(row).Property(item => item.Version).IsModified = false;
        }

        var result = await ApplySelectionsAsync(replacement, selections, ct);
        if (result != SchedulingResult.Saved)
        {
            return (result, null);
        }

        if (ThursdayEventType.Matches(replacement.Title))
        {
            await database.Database.ExecuteSqlInterpolatedAsync(
                $"EXEC sys.sp_set_session_context @key=N'cena.event_editor_id', @value={editorUserId}", ct);
            try
            {
                await database.SaveChangesAsync(ct);
            }
            finally
            {
                await database.Database.ExecuteSqlRawAsync(
                    "EXEC sys.sp_set_session_context @key=N'cena.event_editor_id', @value=NULL", CancellationToken.None);
            }
        }
        else
        {
            await database.SaveChangesAsync(ct);
        }
        await transaction.CommitAsync(ct);
        return (SchedulingResult.Saved, replacement);
    }

    /// <summary>Checks the team membership and locks it against role changes until the save finishes.</summary>
    private async Task<bool> LockLeadershipAsync(string teamId, string userId, CancellationToken ct)
    {
        var leaders = await database.Database.SqlQuery<int>($"""
            SELECT 1 AS [Value] FROM dbo.team_members WITH (HOLDLOCK, INDEX(PK_team_members))
            WHERE [TeamId] = {teamId} AND [MemberId] = {userId} AND [Role] = 'LEADER'

            """).ToListAsync(ct);
        return leaders.Count != 0;
    }

    /// <summary>Checks the original event fields that the editor used as its baseline.</summary>
    private static bool Matches(Event stored, Event expected) =>
        stored.Title == expected.Title && stored.Status == expected.Status &&
        stored.StartsAt == expected.StartsAt && stored.EndsAt == expected.EndsAt &&
        stored.TimeZone.Id == expected.TimeZone.Id && stored.Description == expected.Description &&
        stored.Location == expected.Location;

    /// <summary>Validates team references and stages assignment changes on the event's tracked entities.</summary>
    private async Task<SchedulingResult> ApplySelectionsAsync(
        Event scheduledEvent, IReadOnlyList<EditorAssignment> selections, CancellationToken ct)
    {
        var teamId = scheduledEvent.TeamId;
        var eventId = scheduledEvent.Id;
        foreach (var selection in selections)
        {
            if (!await database.Set<TeamPosition>().AnyAsync(
                    position => position.TeamId == teamId && position.Id == selection.PositionId, ct)
                || selection.UserId is { } memberId && !await database.Set<TeamMember>().AnyAsync(
                    member => member.TeamId == teamId && member.MemberId == memberId, ct))
            {
                return SchedulingResult.Missing;
            }

            if (selection.SlotId is null)
            {
                database.Add(new ManualAssignment(Guid.NewGuid().ToString("N"), teamId, eventId,
                    selection.PositionId, selection.UserId));
                continue;
            }

            var slot = await database.Set<ManualAssignment>().SingleOrDefaultAsync(assignment =>
                assignment.TeamId == teamId && assignment.EventId == eventId && assignment.Id == selection.SlotId, ct);
            if (slot is null || slot.PositionId != selection.PositionId || slot.MemberId != selection.PreviousUserId)
            {
                return SchedulingResult.Conflict;
            }

            slot.Reassign(selection.UserId);
        }

        return SchedulingResult.Saved;
    }
}
