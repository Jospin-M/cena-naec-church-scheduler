using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public sealed class ListTeamEvents(ITeamRepository teams, IEventRepository events, TimeProvider clock)
{
    /// <summary>Lists a team's events in schedule order, optionally starting at the current time, or returns null for a missing team.</summary>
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
