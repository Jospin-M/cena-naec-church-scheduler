namespace ChurchScheduler.Application;

public readonly record struct ExternalUser(Guid TenantId, Guid ObjectId);

public sealed record TeamAccess(
    string TeamId, string? MemberId, bool IsTeamLeader, bool IsOrganizationAdmin)
{
    public bool CanManageEvents => IsTeamLeader || IsOrganizationAdmin;
}

public interface ISchedulingIdentity
{
    Task<Guid> GetOrCreateUserAsync(ExternalUser identity, CancellationToken ct);
    Task<TeamAccess?> GetTeamAccessAsync(string teamId, Guid userId, CancellationToken ct);
}
