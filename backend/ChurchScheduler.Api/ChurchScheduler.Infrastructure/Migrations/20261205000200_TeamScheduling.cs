using ChurchScheduler.Application;
using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Infrastructure;
using Microsoft.EntityFrameworkCore.Metadata.Builders;
using Microsoft.EntityFrameworkCore.Migrations;

namespace ChurchScheduler.Infrastructure.Migrations;

[DbContext(typeof(SchedulingDbContext))]
[Migration("20261205000200_TeamScheduling")]
public sealed class TeamScheduling : Migration
{
    /// <summary>Adds team memberships, positions, and event availability with team-scoped foreign keys.</summary>
    protected override void Up(MigrationBuilder migrationBuilder) => migrationBuilder.Sql("""
        ALTER TABLE events ADD CONSTRAINT "AK_events_TeamId_Id" UNIQUE ("TeamId", "Id");
        CREATE TABLE team_members (
            "TeamId" text NOT NULL,
            "MemberId" text NOT NULL,
            "Name" text NOT NULL,
            "Role" text NOT NULL,
            CONSTRAINT "FK_team_members_teams_TeamId" FOREIGN KEY ("TeamId") REFERENCES teams ("Id") ON DELETE RESTRICT,
            CONSTRAINT "PK_team_members" PRIMARY KEY ("TeamId", "MemberId"),
            CONSTRAINT "CK_team_members_role" CHECK ("Role" IN ('LEADER', 'MEMBER'))
        );
        CREATE TABLE team_positions (
            "TeamId" text NOT NULL,
            "Id" text NOT NULL,
            "Name" text NOT NULL,
            CONSTRAINT "FK_team_positions_teams_TeamId" FOREIGN KEY ("TeamId") REFERENCES teams ("Id") ON DELETE RESTRICT,
            CONSTRAINT "PK_team_positions" PRIMARY KEY ("TeamId", "Id")
        );
        CREATE UNIQUE INDEX "IX_team_positions_TeamId_Name" ON team_positions ("TeamId", "Name");
        CREATE TABLE event_availability (
            "TeamId" text NOT NULL,
            "EventId" text COLLATE "C" NOT NULL,
            "MemberId" text NOT NULL,
            "Status" text NOT NULL,
            CONSTRAINT "PK_event_availability" PRIMARY KEY ("TeamId", "EventId", "MemberId"),
            CONSTRAINT "FK_event_availability_events_TeamId_EventId"
                FOREIGN KEY ("TeamId", "EventId") REFERENCES events ("TeamId", "Id") ON DELETE RESTRICT,
            CONSTRAINT "FK_event_availability_team_members_TeamId_MemberId"
                FOREIGN KEY ("TeamId", "MemberId") REFERENCES team_members ("TeamId", "MemberId") ON DELETE RESTRICT,
            CONSTRAINT "CK_event_availability_status" CHECK ("Status" IN ('AVAILABLE', 'UNAVAILABLE'))
        );
        CREATE INDEX "IX_event_availability_TeamId_MemberId" ON event_availability ("TeamId", "MemberId");
        """);

    /// <summary>Removes the team scheduling tables and the event alternate key.</summary>
    protected override void Down(MigrationBuilder migrationBuilder) => migrationBuilder.Sql("""
        DROP TABLE event_availability;
        DROP TABLE team_positions;
        DROP TABLE team_members;
        ALTER TABLE events DROP CONSTRAINT "AK_events_TeamId_Id";
        """);

    /// <summary>Describes the schema after adding team scheduling.</summary>
    protected override void BuildTargetModel(ModelBuilder modelBuilder)
    {
        InitialScheduling.BuildInitialModel(modelBuilder);
        Configure(modelBuilder, snapshot: true);
    }

    /// <summary>Applies the team scheduling mappings to either the runtime model or a migration snapshot.</summary>
    internal static void Configure(ModelBuilder model, bool snapshot)
    {
        // Snapshots use entity names to capture the schema independently of current CLR types.
        EntityTypeBuilder Entity<T>() => snapshot ? model.Entity(typeof(T).FullName!) : model.Entity(typeof(T));

        Entity<EventRow>().HasAlternateKey("TeamId", "Id");
        var members = Entity<TeamMember>();
        members.ToTable("team_members", table =>
            table.HasCheckConstraint("CK_team_members_role", "\"Role\" IN ('LEADER', 'MEMBER')"));
        RequiredText(members, "TeamId", "MemberId", "Name", "Role");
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
        availability.Property<string>("EventId").UseCollation("C");
        availability.HasKey("TeamId", "EventId", "MemberId");
        availability.HasIndex("TeamId", "MemberId");
        availability.HasOne(typeof(EventRow).FullName!, null).WithMany().HasForeignKey("TeamId", "EventId")
            .HasPrincipalKey("TeamId", "Id").OnDelete(DeleteBehavior.Restrict);
        availability.HasOne(typeof(TeamMember).FullName!, null).WithMany().HasForeignKey("TeamId", "MemberId")
            .OnDelete(DeleteBehavior.Restrict);
    }

    /// <summary>Configures the specified fields as required PostgreSQL text columns.</summary>
    internal static void RequiredText(EntityTypeBuilder entity, params string[] names)
    {
        foreach (var name in names)
        {
            entity.Property<string>(name).HasColumnType("text").IsRequired();
        }
    }
}
