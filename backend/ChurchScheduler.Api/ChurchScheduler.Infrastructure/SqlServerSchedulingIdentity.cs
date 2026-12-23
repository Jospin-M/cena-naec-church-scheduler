using ChurchScheduler.Application;
using ChurchScheduler.Domain;
using Microsoft.EntityFrameworkCore;

namespace ChurchScheduler.Infrastructure;

public sealed class SqlServerSchedulingIdentity(SchedulingDbContext database) : ISchedulingIdentity
{
    public async Task<Guid> GetOrCreateUserAsync(ExternalUser identity, CancellationToken ct)
    {
        var users = database.Set<SchedulingUser>().Where(user =>
            user.TenantId == identity.TenantId && user.ObjectId == identity.ObjectId);
        var userId = await users.Select(user => (Guid?)user.Id).SingleOrDefaultAsync(ct);
        if (userId is not null)
        {
            return userId.Value;
        }

        await database.Database.ExecuteSqlInterpolatedAsync($"""
            INSERT INTO dbo.scheduling_users (Id, TenantId, ObjectId)
            SELECT {Guid.NewGuid()}, {identity.TenantId}, {identity.ObjectId}
            WHERE NOT EXISTS (
                SELECT 1 FROM dbo.scheduling_users WITH (UPDLOCK, HOLDLOCK)
                WHERE TenantId = {identity.TenantId} AND ObjectId = {identity.ObjectId}
            )
            """, ct);

        return await users.Select(user => user.Id).SingleAsync(ct);
    }

    public Task<TeamAccess?> GetTeamAccessAsync(string teamId, Guid userId, CancellationToken ct)
    {
        var query =
            from team in database.Teams
            where team.Id == teamId
            from membership in (
                from link in database.Set<TeamUser>()
                join member in database.Set<TeamMember>()
                    on new { link.TeamId, link.MemberId } equals new { member.TeamId, member.MemberId }
                where link.TeamId == team.Id && link.UserId == userId
                select member).DefaultIfEmpty()
            let organizationId = EF.Property<Guid?>(team, "OrganizationId")
            select new TeamAccess(team.Id, membership.MemberId, membership.Role == "LEADER",
                database.Set<OrganizationAdmin>().Any(admin =>
                    admin.OrganizationId == organizationId && admin.UserId == userId));

        return query.SingleOrDefaultAsync(ct);
    }
}

internal sealed record SchedulingUser(Guid Id, Guid TenantId, Guid ObjectId);
internal sealed record SchedulingOrganization(Guid Id, string Name);
internal sealed record OrganizationAdmin(Guid OrganizationId, Guid UserId);
internal sealed record TeamUser(string TeamId, string MemberId, Guid UserId);
