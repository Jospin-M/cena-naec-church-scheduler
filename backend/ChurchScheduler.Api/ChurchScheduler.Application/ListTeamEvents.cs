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

        var snapshot = await events.ListForTeamAsync(teamId, cancellationToken);
        var now = clock.GetUtcNow();
        return snapshot.Where(item => !upcoming || item.StartsAt >= now)
            .OrderBy(item => item.StartsAt)
            .ThenBy(item => item.Id, StringComparer.Ordinal)
            .ToArray();
    }
}
