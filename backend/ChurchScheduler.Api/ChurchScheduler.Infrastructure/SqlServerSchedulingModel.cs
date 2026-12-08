using ChurchScheduler.Application;
using ChurchScheduler.Domain;
using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Metadata.Builders;

namespace ChurchScheduler.Infrastructure;

internal static class SqlServerSchedulingModel
{
    /// <summary>Applies the team scheduling mappings for the SQL Server runtime model.</summary>
    internal static void ConfigureTeam(ModelBuilder model)
    {
        EntityTypeBuilder Entity<T>() => model.Entity(typeof(T));

        Entity<EventRow>().HasAlternateKey("TeamId", "Id");
        var members = Entity<TeamMember>();
        members.ToTable("team_members", table =>
            table.HasCheckConstraint("CK_team_members_role", "\"Role\" IN ('LEADER', 'MEMBER')"));
        RequiredText(members, "TeamId", "MemberId", "Role");
        members.Property<string>("Name").IsRequired();
        members.HasKey("TeamId", "MemberId");
        members.HasOne("ChurchScheduler.Domain.Team", null).WithMany().HasForeignKey("TeamId")
            .OnDelete(DeleteBehavior.Restrict);

        var positions = Entity<TeamPosition>();
        positions.ToTable("team_positions");
        RequiredText(positions, "TeamId", "Id", "Name");
        positions.HasKey("TeamId", "Id");
        positions.HasIndex("TeamId", "Name").IsUnique();
        positions.HasOne("ChurchScheduler.Domain.Team", null).WithMany().HasForeignKey("TeamId")
            .OnDelete(DeleteBehavior.Restrict);

        var availability = Entity<EventAvailability>();
        availability.ToTable("event_availability", table =>
            table.HasCheckConstraint("CK_event_availability_status", "\"Status\" IN ('AVAILABLE', 'UNAVAILABLE')"));
        RequiredText(availability, "TeamId", "EventId", "MemberId", "Status");
        availability.Property<string>("EventId").HasMaxLength(128);
        availability.HasKey("TeamId", "EventId", "MemberId");
        availability.HasIndex("TeamId", "MemberId");
        availability.HasOne(typeof(EventRow).FullName!, null).WithMany().HasForeignKey("TeamId", "EventId")
            .HasPrincipalKey("TeamId", "Id").OnDelete(DeleteBehavior.Restrict);
        availability.HasOne(typeof(TeamMember).FullName!, null).WithMany().HasForeignKey("TeamId", "MemberId")
            .OnDelete(DeleteBehavior.Restrict);
    }

    /// <summary>Configures the specified fields as required, bounded SQL Server string columns.</summary>
    internal static void RequiredText(EntityTypeBuilder entity, params string[] names)
    {
        foreach (var name in names)
        {
            entity.Property<string>(name).HasMaxLength(128).IsRequired();
        }
    }
    /// <summary>Applies assignment mappings for the SQL Server runtime model.</summary>
    internal static void ConfigureAssignments(ModelBuilder model)
    {
        var assignment = model.Entity(typeof(ManualAssignment));
        assignment.ToTable("assignments", table => table.HasCheckConstraint("CK_assignments_response",
            """
            "Response" IN ('PENDING', 'CONFIRMED', 'DECLINED')
                AND ("MemberId" IS NOT NULL OR "Response" = 'PENDING')
            """));
        RequiredText(assignment, "Id", "TeamId", "EventId", "PositionId", "Response");
        assignment.Property<string>("EventId").HasMaxLength(128);
        assignment.Property<string>("MemberId").HasMaxLength(128);
        assignment.HasKey("Id");
        assignment.HasIndex("TeamId", "EventId");
        assignment.HasIndex("TeamId", "PositionId");
        assignment.HasIndex("TeamId", "MemberId");
        assignment.HasOne(typeof(EventRow).FullName!, null).WithMany().HasForeignKey("TeamId", "EventId")
            .HasPrincipalKey("TeamId", "Id").OnDelete(DeleteBehavior.Restrict);
        assignment.HasOne(typeof(Application.TeamPosition).FullName!, null).WithMany()
            .HasForeignKey("TeamId", "PositionId").OnDelete(DeleteBehavior.Restrict);
        assignment.HasOne(typeof(Application.TeamMember).FullName!, null).WithMany()
            .HasForeignKey("TeamId", "MemberId").OnDelete(DeleteBehavior.Restrict);
    }
}
