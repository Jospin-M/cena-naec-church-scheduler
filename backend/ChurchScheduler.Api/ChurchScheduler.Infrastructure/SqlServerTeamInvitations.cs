using System.Security.Cryptography;
using System.Text;
using ChurchScheduler.Application;
using ChurchScheduler.Domain;
using Microsoft.EntityFrameworkCore;

namespace ChurchScheduler.Infrastructure;

public sealed class SqlServerTeamInvitations(
    SchedulingDbContext database, ISchedulingIdentity identities, TimeProvider clock) : ITeamInvitations
{
    public async Task<(SchedulingResult Result, IssuedInvitation? Invitation)> IssueAsync(
        string teamId, string memberId, ExternalUser recipient, Guid issuerId, CancellationToken ct)
    {
        var access = await identities.GetTeamAccessAsync(teamId, issuerId, ct);
        if (access?.CanManageEvents != true)
        {
            return (SchedulingResult.Forbidden, null);
        }

        var organizationId = await database.Teams.Where(team => team.Id == teamId)
            .Select(team => EF.Property<Guid?>(team, "OrganizationId")).SingleOrDefaultAsync(ct);
        var member = await database.Set<TeamMember>().FindAsync([teamId, memberId], ct);
        if (organizationId is null || member is null)
        {
            return (SchedulingResult.Missing, null);
        }
        if (!CanInvite(access, member.Role))
        {
            return (SchedulingResult.Forbidden, null);
        }
        if (await database.Set<TeamUser>().AnyAsync(link => link.TeamId == teamId && link.MemberId == memberId, ct))
        {
            return (SchedulingResult.Conflict, null);
        }

        var token = Convert.ToHexString(RandomNumberGenerator.GetBytes(32));
        var invitation = new TeamInvitation
        {
            Id = Guid.NewGuid(),
            TeamId = teamId,
            MemberId = memberId,
            OrganizationId = organizationId.Value,
            Role = member.Role,
            TargetTenantId = recipient.TenantId,
            TargetObjectId = recipient.ObjectId,
            TokenDigest = Digest(token),
            ExpiresAt = clock.GetUtcNow().AddDays(7)
        };
        database.Add(invitation);
        await database.SaveChangesAsync(ct);
        return (SchedulingResult.Saved, new(invitation.Id, token, invitation.ExpiresAt));
    }

    public async Task<SchedulingResult> RevokeAsync(string teamId, Guid invitationId, Guid actorId, CancellationToken ct)
    {
        var access = await identities.GetTeamAccessAsync(teamId, actorId, ct);
        if (access?.CanManageEvents != true)
        {
            return SchedulingResult.Forbidden;
        }

        var now = clock.GetUtcNow();
        var changed = await database.Set<TeamInvitation>()
            .Where(item => item.Id == invitationId && item.TeamId == teamId
                && item.ConsumedAt == null && item.RevokedAt == null
                && (access.IsOrganizationAdmin || item.Role == "MEMBER")
                && database.Teams.Any(team => team.Id == teamId
                    && EF.Property<Guid?>(team, "OrganizationId") == item.OrganizationId))
            .ExecuteUpdateAsync(update => update.SetProperty(item => item.RevokedAt, now), ct);
        return changed == 1 ? SchedulingResult.Saved : SchedulingResult.Missing;
    }

    public async Task<SchedulingResult> RedeemAsync(string token, ExternalUser recipient, CancellationToken ct)
    {
        var invitation = await database.Set<TeamInvitation>().AsNoTracking().SingleOrDefaultAsync(item =>
            item.TokenDigest == Digest(token) && item.TargetTenantId == recipient.TenantId
            && item.TargetObjectId == recipient.ObjectId, ct);
        if (invitation is null)
        {
            return SchedulingResult.Missing;
        }
        var userId = await identities.GetOrCreateUserAsync(recipient, ct);

        await using var transaction = await database.Database.BeginTransactionAsync(ct);
        // Serialize redemptions for this user and this roster entry, including parallel invitations.
        await database.Database.SqlQuery<Guid>($"""
            SELECT Id AS [Value] FROM dbo.scheduling_users WITH (UPDLOCK, HOLDLOCK) WHERE Id = {userId}
            """).SingleAsync(ct);
        var role = await database.Database.SqlQuery<string>($"""
            SELECT Role AS [Value] FROM dbo.team_members WITH (UPDLOCK, HOLDLOCK)
            WHERE TeamId = {invitation.TeamId} AND MemberId = {invitation.MemberId}
            """).SingleOrDefaultAsync(ct);
        var organizationId = await database.Database.SqlQuery<Guid?>($"""
            SELECT OrganizationId AS [Value] FROM dbo.teams WITH (HOLDLOCK) WHERE Id = {invitation.TeamId}
            """).SingleOrDefaultAsync(ct);
        if (role != invitation.Role || organizationId != invitation.OrganizationId
            || await database.Set<TeamUser>().AnyAsync(link => link.TeamId == invitation.TeamId
                && (link.UserId == userId || link.MemberId == invitation.MemberId), ct))
        {
            return SchedulingResult.Conflict;
        }

        var now = clock.GetUtcNow();
        var consumed = await database.Set<TeamInvitation>()
            .Where(item => item.Id == invitation.Id && item.ExpiresAt > now
                && item.RevokedAt == null && item.ConsumedAt == null)
            .ExecuteUpdateAsync(update => update.SetProperty(item => item.ConsumedAt, now), ct);
        if (consumed != 1)
        {
            return SchedulingResult.Conflict;
        }

        database.Add(new TeamUser(invitation.TeamId, invitation.MemberId, userId));
        await database.SaveChangesAsync(ct);
        await transaction.CommitAsync(ct);
        return SchedulingResult.Saved;
    }

    private static bool CanInvite(TeamAccess access, string role) =>
        access.IsOrganizationAdmin || (access.IsTeamLeader && role == "MEMBER");

    private static string Digest(string token) =>
        Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(token)));
}

internal sealed class TeamInvitation
{
    public Guid Id { get; init; }
    public required string TeamId { get; init; }
    public required string MemberId { get; init; }
    public Guid OrganizationId { get; init; }
    public required string Role { get; init; }
    public Guid TargetTenantId { get; init; }
    public Guid TargetObjectId { get; init; }
    public required string TokenDigest { get; init; }
    public DateTimeOffset ExpiresAt { get; init; }
    public DateTimeOffset? RevokedAt { get; private set; }
    public DateTimeOffset? ConsumedAt { get; private set; }
}
