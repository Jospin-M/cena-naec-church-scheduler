using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public sealed class TeamOperations(ITeamRepository teams)
{
    public async Task<Team?> CreateAsync(
        string id, string name, string? description, CancellationToken cancellationToken)
    {
        var team = new Team(id, name, description);
        return await teams.TryAddAsync(team, cancellationToken) ? team : null;
    }

    public Task<Team?> GetAsync(string id, CancellationToken cancellationToken) =>
        teams.GetAsync(id, cancellationToken);

    public Task<IReadOnlyList<Team>> ListAsync(CancellationToken cancellationToken) =>
        teams.ListAsync(cancellationToken);
}
