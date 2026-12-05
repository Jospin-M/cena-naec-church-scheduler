using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public sealed class ListTeamEvents(ITeamRepository teams, IEventRepository events, TimeProvider clock)
{
    public async Task<IReadOnlyList<Event>?> ExecuteAsync(
        string teamId, bool upcoming, CancellationToken cancellationToken)
    {
        if (await teams.GetAsync(teamId, cancellationToken) is null)
        {
            return null;
        }

        return await events.ListForTeamAsync(teamId, cancellationToken, upcoming ? clock.GetUtcNow() : null);
    }
}
