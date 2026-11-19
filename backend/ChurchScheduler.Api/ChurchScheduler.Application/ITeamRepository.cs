using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public interface ITeamRepository
{
    Task<bool> TryAddAsync(Team team, CancellationToken cancellationToken);
    Task<Team?> GetAsync(string id, CancellationToken cancellationToken);
    Task<IReadOnlyList<Team>> ListAsync(CancellationToken cancellationToken);
}
