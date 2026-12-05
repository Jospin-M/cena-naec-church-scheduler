using ChurchScheduler.Application;
using ChurchScheduler.Domain;
using Microsoft.EntityFrameworkCore;
using Npgsql;

namespace ChurchScheduler.Infrastructure;

public sealed class PostgresTeamScheduling(SchedulingDbContext database) : ITeamScheduling
{
    public async Task<IReadOnlyList<TeamMember>?> ListMembersAsync(string teamId, CancellationToken ct) =>
        await TeamExistsAsync(teamId, ct)
            ? await database.Set<TeamMember>().AsNoTracking().Where(row => row.TeamId == teamId)
                .OrderBy(row => row.Name).ThenBy(row => row.MemberId).ToListAsync(ct)
            : null;

    public async Task<IReadOnlyList<TeamPosition>?> ListPositionsAsync(string teamId, CancellationToken ct) =>
        await TeamExistsAsync(teamId, ct)
            ? await database.Set<TeamPosition>().AsNoTracking().Where(row => row.TeamId == teamId)
                .OrderBy(row => row.Name).ThenBy(row => row.Id).ToListAsync(ct)
            : null;

    public async Task<SchedulingResult> SaveMemberAsync(TeamMember member, CancellationToken ct)
    {
        if (!await TeamExistsAsync(member.TeamId, ct))
        {
            return SchedulingResult.Missing;
        }

        await database.Database.ExecuteSqlInterpolatedAsync($"""
            INSERT INTO team_members ("TeamId", "MemberId", "Name", "Role")
            VALUES ({member.TeamId}, {member.MemberId}, {member.Name}, {member.Role})
            ON CONFLICT ("TeamId", "MemberId") DO UPDATE SET "Name" = EXCLUDED."Name", "Role" = EXCLUDED."Role"
            """, ct);
        return SchedulingResult.Saved;
    }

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
            error.InnerException is PostgresException { SqlState: PostgresErrorCodes.UniqueViolation })
        {
            database.Entry(position).State = EntityState.Detached;
            return SchedulingResult.Conflict;
        }
    }

    public async Task<IReadOnlyList<EventAvailability>?> ListAvailabilityAsync(
        string teamId, string eventId, CancellationToken ct) =>
        await database.Events.AnyAsync(row => row.TeamId == teamId && row.Id == eventId, ct)
            ? await database.Set<EventAvailability>().AsNoTracking()
                .Where(row => row.TeamId == teamId && row.EventId == eventId)
                .OrderBy(row => row.MemberId).ToListAsync(ct)
            : null;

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
            INSERT INTO event_availability ("TeamId", "EventId", "MemberId", "Status")
            VALUES ({availability.TeamId}, {availability.EventId}, {availability.MemberId}, {availability.Status})
            ON CONFLICT ("TeamId", "EventId", "MemberId") DO UPDATE SET "Status" = EXCLUDED."Status"
            """, ct);
        await transaction.CommitAsync(ct);
        return SchedulingResult.Saved;
    }

    internal static async Task<Event.EventStatus?> LockEventAsync(
        SchedulingDbContext database, string teamId, string eventId, CancellationToken ct)
    {
        var rows = await database.Events.FromSqlInterpolated($"""
            SELECT *, xmin FROM events WHERE "TeamId" = {teamId} AND "Id" = {eventId} FOR UPDATE
            """).AsNoTracking().ToListAsync(ct);
        return rows.SingleOrDefault()?.Status;
    }

    private Task<bool> TeamExistsAsync(string teamId, CancellationToken ct) =>
        database.Teams.AnyAsync(row => row.Id == teamId, ct);
}
