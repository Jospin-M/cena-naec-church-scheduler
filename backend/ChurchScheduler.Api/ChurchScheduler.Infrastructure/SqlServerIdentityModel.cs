using ChurchScheduler.Application;
using ChurchScheduler.Domain;
using Microsoft.EntityFrameworkCore;

namespace ChurchScheduler.Infrastructure;

internal static class SqlServerIdentityModel
{
    internal static void Configure(ModelBuilder model)
    {
        model.Entity<SchedulingUser>(user =>
        {
            user.ToTable("scheduling_users");
            user.HasKey(item => item.Id);
            user.HasIndex(item => new { item.TenantId, item.ObjectId }).IsUnique();
        });
        model.Entity<SchedulingOrganization>(organization =>
        {
            organization.ToTable("organizations");
            organization.HasKey(item => item.Id);
            organization.Property(item => item.Name).HasMaxLength(128);
        });
        model.Entity<Team>().HasOne<SchedulingOrganization>().WithMany().HasForeignKey("OrganizationId")
            .OnDelete(DeleteBehavior.Restrict);
        model.Entity<OrganizationAdmin>(admin =>
        {
            admin.ToTable("organization_admins");
            admin.HasKey(item => new { item.OrganizationId, item.UserId });
            admin.HasOne<SchedulingOrganization>().WithMany().HasForeignKey(item => item.OrganizationId);
            admin.HasOne<SchedulingUser>().WithMany().HasForeignKey(item => item.UserId);
        });
        model.Entity<TeamUser>(link =>
        {
            link.ToTable("team_users");
            link.HasKey(item => new { item.TeamId, item.MemberId });
            link.Property(item => item.TeamId).HasMaxLength(128);
            link.Property(item => item.MemberId).HasMaxLength(128);
            link.HasIndex(item => new { item.TeamId, item.UserId }).IsUnique();
            link.HasOne<TeamMember>().WithOne().HasForeignKey<TeamUser>(item => new { item.TeamId, item.MemberId });
            link.HasOne<SchedulingUser>().WithMany().HasForeignKey(item => item.UserId);
        });
        model.Entity<TeamInvitation>(invitation =>
        {
            invitation.ToTable("team_invitations");
            invitation.HasKey(item => item.Id);
            invitation.Property(item => item.TeamId).HasMaxLength(128);
            invitation.Property(item => item.MemberId).HasMaxLength(128);
            invitation.Property(item => item.Role).HasMaxLength(128);
            invitation.Property(item => item.TokenDigest).HasMaxLength(64);
            invitation.HasIndex(item => item.TokenDigest).IsUnique();
            invitation.HasOne<SchedulingOrganization>().WithMany().HasForeignKey(item => item.OrganizationId)
                .OnDelete(DeleteBehavior.Restrict);
            invitation.HasOne<TeamMember>().WithMany().HasForeignKey(item => new { item.TeamId, item.MemberId })
                .OnDelete(DeleteBehavior.Restrict);
        });
    }
}
