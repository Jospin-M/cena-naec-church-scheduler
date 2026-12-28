using ChurchScheduler.Application;
using ChurchScheduler.Domain;
using Microsoft.EntityFrameworkCore;
using Microsoft.Data.SqlClient;

namespace ChurchScheduler.Infrastructure;

public sealed class SqlServerTeamScheduling(SchedulingDbContext database) : ITeamScheduling
{
    /// <summary>Reads the roster in name and member ID order after checking the team exists.</summary>
    public async Task<IReadOnlyList<TeamMember>?> ListMembersAsync(string teamId, CancellationToken ct) =>
        await TeamExistsAsync(teamId, ct)
            ? await database.Set<TeamMember>().AsNoTracking().Where(row => row.TeamId == teamId)
                .OrderBy(row => row.Name).ThenBy(row => row.MemberId).ToListAsync(ct)
            : null;

    /// <summary>Reads the team's positions in name and ID order after checking the team exists.</summary>
    public async Task<IReadOnlyList<TeamPosition>?> ListPositionsAsync(string teamId, CancellationToken ct) =>
        await TeamExistsAsync(teamId, ct)
            ? await database.Set<TeamPosition>().AsNoTracking().Where(row => row.TeamId == teamId)
                .OrderBy(row => row.Name).ThenBy(row => row.Id).ToListAsync(ct)
            : null;

    /// <summary>Uses a SQL Server upsert to insert or replace the member's name and team role.</summary>
    public async Task<SchedulingResult> SaveMemberAsync(
        TeamMember member, CancellationToken ct, bool canManageLeaders = true)
    {
        if (!await TeamExistsAsync(member.TeamId, ct))
        {
            return SchedulingResult.Missing;
        }

        await using var transaction = await database.Database.BeginTransactionAsync(ct);
        if (!canManageLeaders)
        {
            var existingRole = await database.Database.SqlQuery<string>($"""
                SELECT [Role] AS [Value] FROM dbo.team_members WITH (UPDLOCK, HOLDLOCK)
                WHERE [TeamId] = {member.TeamId} AND [MemberId] = {member.MemberId}
                """).SingleOrDefaultAsync(ct);
            if (member.Role != "MEMBER" || existingRole == "LEADER")
            {
                return SchedulingResult.Forbidden;
            }
        }
        await database.Database.ExecuteSqlInterpolatedAsync($"""
            UPDATE dbo.team_members WITH (UPDLOCK, SERIALIZABLE)
                SET [Name] = {member.Name}, [Role] = {member.Role}
                WHERE [TeamId] = {member.TeamId} AND [MemberId] = {member.MemberId};
            IF @@ROWCOUNT = 0
                INSERT INTO dbo.team_members ([TeamId], [MemberId], [Name], [Role])
                VALUES ({member.TeamId}, {member.MemberId}, {member.Name}, {member.Role});
            """, ct);
        await transaction.CommitAsync(ct);
        return SchedulingResult.Saved;
    }

    /// <summary>Inserts a team position and maps a unique constraint violation to a conflict.</summary>
    public async Task<SchedulingResult> AddPositionAsync(TeamPosition position, CancellationToken ct)
    {
        if (!await TeamExistsAsync(position.TeamId, ct))
        {
            return SchedulingResult.Missing;
        }

        database.Add(position);
        try
        {
            await database.SaveChangesAsync(ct);
            return SchedulingResult.Saved;
        }
        catch (DbUpdateException error) when (
            error.InnerException is SqlException { Number: 2601 or 2627 })
        {
            database.Entry(position).State = EntityState.Detached;
            return SchedulingResult.Conflict;
        }
    }

    /// <summary>Reads declarations for one event in member ID order.</summary>
    public async Task<IReadOnlyList<EventAvailability>?> ListAvailabilityAsync(
        string teamId, string eventId, CancellationToken ct) =>
        await database.Events.AnyAsync(row => row.TeamId == teamId && row.Id == eventId, ct)
            ? await database.Set<EventAvailability>().AsNoTracking()
                .Where(row => row.TeamId == teamId && row.EventId == eventId)
                .OrderBy(row => row.MemberId).ToListAsync(ct)
            : null;

    /// <summary>Locks the event and upserts the declaration after checking membership and lifecycle status.</summary>
    public async Task<SchedulingResult> SaveAvailabilityAsync(EventAvailability availability, CancellationToken ct)
    {
        await using var transaction = await database.Database.BeginTransactionAsync(ct);
        var status = await LockEventAsync(database, availability.TeamId, availability.EventId, ct);
        if (status is null || !await database.Set<TeamMember>().AnyAsync(
            row => row.TeamId == availability.TeamId && row.MemberId == availability.MemberId, ct))
        {
            return SchedulingResult.Missing;
        }

        if (status == Event.EventStatus.CANCELLED)
        {
            return SchedulingResult.Conflict;
        }

        await database.Database.ExecuteSqlInterpolatedAsync($"""
            UPDATE dbo.event_availability SET [Status] = {availability.Status}
                WHERE [TeamId] = {availability.TeamId} AND [EventId] = {availability.EventId}
                    AND [MemberId] = {availability.MemberId};
            IF @@ROWCOUNT = 0
                INSERT INTO dbo.event_availability ([TeamId], [EventId], [MemberId], [Status])
                VALUES ({availability.TeamId}, {availability.EventId}, {availability.MemberId}, {availability.Status});
            """, ct);
        await transaction.CommitAsync(ct);
        return SchedulingResult.Saved;
    }

    /// <inheritdoc />
    public async Task<SchedulingResult> ClearAvailabilityAsync(
        string teamId, string eventId, string memberId, CancellationToken ct)
    {
        await using var transaction = await database.Database.BeginTransactionAsync(ct);
        var status = await LockEventAsync(database, teamId, eventId, ct);
        if (status is null)
        {
            return SchedulingResult.Missing;
        }

        if (status == Event.EventStatus.CANCELLED)
        {
            return SchedulingResult.Conflict;
        }

        await database.Set<EventAvailability>()
            .Where(row => row.TeamId == teamId && row.EventId == eventId && row.MemberId == memberId)
            .ExecuteDeleteAsync(ct);
        await transaction.CommitAsync(ct);
        return SchedulingResult.Saved;
    }

    /// <summary>Locks the event row in the active transaction and returns its current status, or null when absent.</summary>
    internal static async Task<Event.EventStatus?> LockEventAsync(
        SchedulingDbContext database, string teamId, string eventId, CancellationToken ct)
    {
        var rows = await database.Events.FromSqlInterpolated($"""
            SELECT * FROM dbo.events WITH (UPDLOCK, HOLDLOCK, INDEX(PK_events))
            WHERE [Id] = {eventId} AND [TeamId] = {teamId}
            """).AsNoTracking().ToListAsync(ct);
        return rows.SingleOrDefault()?.Status;
    }

    /// <summary>Checks whether the team ID exists in SQL Server.</summary>
    private Task<bool> TeamExistsAsync(string teamId, CancellationToken ct) =>
        database.Teams.AnyAsync(row => row.Id == teamId, ct);
}
