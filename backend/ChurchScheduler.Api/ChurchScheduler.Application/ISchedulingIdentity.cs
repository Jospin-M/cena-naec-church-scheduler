using ChurchScheduler.Domain;

namespace ChurchScheduler.Application;

public readonly record struct ExternalUser(Guid TenantId, Guid ObjectId);

public sealed record TeamAccess(
    string TeamId, string? MemberId, bool IsTeamLeader, bool IsOrganizationAdmin)
{
    public bool CanManageEvents => IsTeamLeader || IsOrganizationAdmin;
    public bool CanReadTeam => MemberId is not null || IsOrganizationAdmin;
}

public interface ISchedulingIdentity
{
    Task<Guid> GetOrCreateUserAsync(ExternalUser identity, CancellationToken ct);
    Task<TeamAccess?> GetTeamAccessAsync(string teamId, Guid userId, CancellationToken ct);
    Task<IReadOnlyList<Team>> ListAccessibleTeamsAsync(Guid userId, CancellationToken ct);
    Task<SchedulingResult> CreateOrganizationTeamAsync(Guid organizationId, Guid userId, Team team, CancellationToken ct);
}
