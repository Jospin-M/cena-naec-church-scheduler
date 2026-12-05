using ChurchScheduler.Application;
using ChurchScheduler.Domain;
using Microsoft.EntityFrameworkCore;

namespace ChurchScheduler.Infrastructure;

public sealed class PostgresEventRepository(SchedulingDbContext database) : IEventRepository
{
    private readonly Dictionary<Event, uint> snapshots = new();

    /// <summary>Inserts the event row and detaches it after the save attempt.</summary>
    public async Task AddAsync(Event scheduledEvent, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        var entry = database.Events.Add(EventRow.FromDomain(scheduledEvent));
        try
        {
            await database.SaveChangesAsync(cancellationToken);
        }
        finally
        {
            entry.State = EntityState.Detached;
        }
    }

    /// <summary>Reads the event and retains its PostgreSQL row version for a subsequent optimistic update.</summary>
    public async Task<Event?> GetAsync(string id, CancellationToken cancellationToken)
    {
        var row = await database.Events.AsNoTracking()
            .SingleOrDefaultAsync(item => item.Id == id, cancellationToken);
        if (row is null)
        {
            return null;
        }

        var item = row.ToDomain();
        snapshots.Add(item, row.Version);
        return item;
    }

    /// <summary>Uses PostgreSQL to filter and sort team events before mapping them to domain objects.</summary>
    public async Task<IReadOnlyList<Event>> ListForTeamAsync(
        string teamId, CancellationToken cancellationToken, DateTimeOffset? startsAtOrAfter = null)
    {
        var query = database.Events.AsNoTracking().Where(item => item.TeamId == teamId);
        if (startsAtOrAfter is { } cutoff)
        {
            var utcCutoff = cutoff.ToUniversalTime();
            query = query.Where(item => item.StartsAt >= utcCutoff);
        }

        var rows = await query.OrderBy(item => item.StartsAt).ThenBy(item => item.Id)
            .ToListAsync(cancellationToken);
        return rows.Select(row => row.ToDomain()).ToArray();
    }

    /// <summary>Replaces an event only if its identity and original PostgreSQL row version still match.</summary>
    public async Task<bool> TryUpdateAsync(Event current, Event replacement, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        if (current.Id != replacement.Id || current.TeamId != replacement.TeamId ||
            !snapshots.Remove(current, out var snapshot))
        {
            return false;
        }

        var row = EventRow.FromDomain(replacement);
        var entry = database.Events.Attach(row);
        entry.Property(item => item.Version).OriginalValue = snapshot;
        entry.State = EntityState.Modified;
        entry.Property(item => item.TeamId).IsModified = false;
        entry.Property(item => item.Version).IsModified = false;

        try
        {
            await database.SaveChangesAsync(cancellationToken);
            return true;
        }
        catch (DbUpdateConcurrencyException)
        {
            return false;
        }
        finally
        {
            entry.State = EntityState.Detached;
        }
    }
}
