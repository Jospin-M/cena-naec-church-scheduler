using System.Collections.Concurrent;
using ChurchScheduler.Application;
using ChurchScheduler.Domain;

namespace ChurchScheduler.Infrastructure;

public sealed class InMemoryTeamRepository : ITeamRepository
{
    private readonly ConcurrentDictionary<string, Team> teams = new(StringComparer.Ordinal);

    public Task<bool> TryAddAsync(Team team, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        return Task.FromResult(teams.TryAdd(team.Id, team));
    }

    public Task<Team?> GetAsync(string id, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        return Task.FromResult(teams.GetValueOrDefault(id));
    }

    public Task<IReadOnlyList<Team>> ListAsync(CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        IReadOnlyList<Team> snapshot = teams.Values.OrderBy(team => team.Id, StringComparer.Ordinal).ToArray();
        return Task.FromResult(snapshot);
    }
}
