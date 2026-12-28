namespace ChurchScheduler.Application;

public sealed record IssuedInvitation(Guid Id, string Token, DateTimeOffset ExpiresAt);

public interface ITeamInvitations
{
    Task<(SchedulingResult Result, IssuedInvitation? Invitation)> IssueAsync(
        string teamId, string memberId, ExternalUser recipient, Guid issuerId, CancellationToken ct);
    Task<SchedulingResult> RevokeAsync(string teamId, Guid invitationId, Guid actorId, CancellationToken ct);
    Task<SchedulingResult> RedeemAsync(string token, ExternalUser recipient, CancellationToken ct);
}
