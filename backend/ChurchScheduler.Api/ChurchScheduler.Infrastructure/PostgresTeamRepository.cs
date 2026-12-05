using ChurchScheduler.Application;
using ChurchScheduler.Domain;
using Microsoft.EntityFrameworkCore;
using Npgsql;

namespace ChurchScheduler.Infrastructure;

public sealed class PostgresTeamRepository(SchedulingDbContext database) : ITeamRepository
{
    /// <summary>Inserts a team and returns false when PostgreSQL rejects a duplicate key.</summary>
    public async Task<bool> TryAddAsync(Team team, CancellationToken cancellationToken)
    {
        database.Teams.Add(team);
        try
        {
            await database.SaveChangesAsync(cancellationToken);
            return true;
        }
        catch (DbUpdateException exception) when (
            exception.InnerException is PostgresException { SqlState: PostgresErrorCodes.UniqueViolation })
        {
            database.Entry(team).State = EntityState.Detached;
            return false;
        }
    }

    /// <summary>Reads a team by ID without tracking it in the EF Core context.</summary>
    public Task<Team?> GetAsync(string id, CancellationToken cancellationToken) =>
        database.Teams.AsNoTracking().SingleOrDefaultAsync(team => team.Id == id, cancellationToken);

    /// <summary>Returns all teams in ordinal ID order.</summary>
    public async Task<IReadOnlyList<Team>> ListAsync(CancellationToken cancellationToken)
    {
        var teams = await database.Teams.AsNoTracking().ToListAsync(cancellationToken);
        return teams.OrderBy(team => team.Id, StringComparer.Ordinal).ToArray();
    }
}
