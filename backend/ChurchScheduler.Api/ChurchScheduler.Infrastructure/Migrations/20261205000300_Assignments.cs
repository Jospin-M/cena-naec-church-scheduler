using ChurchScheduler.Domain;
using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Infrastructure;
using Microsoft.EntityFrameworkCore.Migrations;

namespace ChurchScheduler.Infrastructure.Migrations;

[DbContext(typeof(SchedulingDbContext))]
[Migration("20261205000300_Assignments")]
public sealed class Assignments : Migration
{
    /// <summary>Creates assignment slots, team-scoped relationships, and response constraints.</summary>
    protected override void Up(MigrationBuilder migrationBuilder) => migrationBuilder.Sql("""
        CREATE TABLE assignments (
            "Id" text NOT NULL,
            "TeamId" text NOT NULL,
            "EventId" text COLLATE "C" NOT NULL,
            "PositionId" text NOT NULL,
            "MemberId" text,
            "Response" text NOT NULL,
            CONSTRAINT "PK_assignments" PRIMARY KEY ("Id"),
            CONSTRAINT "FK_assignments_events_TeamId_EventId"
                FOREIGN KEY ("TeamId", "EventId") REFERENCES events ("TeamId", "Id") ON DELETE RESTRICT,
            CONSTRAINT "FK_assignments_team_positions_TeamId_PositionId"
                FOREIGN KEY ("TeamId", "PositionId") REFERENCES team_positions ("TeamId", "Id") ON DELETE RESTRICT,
            CONSTRAINT "FK_assignments_team_members_TeamId_MemberId"
                FOREIGN KEY ("TeamId", "MemberId") REFERENCES team_members ("TeamId", "MemberId") ON DELETE RESTRICT,
            CONSTRAINT "CK_assignments_response"
                CHECK ("Response" IN ('PENDING', 'CONFIRMED', 'DECLINED')
                    AND ("MemberId" IS NOT NULL OR "Response" = 'PENDING'))
        );
        CREATE INDEX "IX_assignments_TeamId_EventId" ON assignments ("TeamId", "EventId");
        CREATE INDEX "IX_assignments_TeamId_PositionId" ON assignments ("TeamId", "PositionId");
        CREATE INDEX "IX_assignments_TeamId_MemberId" ON assignments ("TeamId", "MemberId");
        """);

    /// <summary>Drops the assignment table.</summary>
    protected override void Down(MigrationBuilder migrationBuilder) =>
        migrationBuilder.DropTable("assignments");

    /// <summary>Describes the schema after adding manual assignments.</summary>
    protected override void BuildTargetModel(ModelBuilder modelBuilder)
    {
        InitialScheduling.BuildInitialModel(modelBuilder);
        TeamScheduling.Configure(modelBuilder, snapshot: true);
        Configure(modelBuilder, snapshot: true);
    }

    /// <summary>Applies assignment mappings to the runtime model or migration snapshot.</summary>
    internal static void Configure(ModelBuilder model, bool snapshot)
    {
        var assignment = snapshot ? model.Entity(typeof(ManualAssignment).FullName!) : model.Entity(typeof(ManualAssignment));
        assignment.ToTable("assignments", table => table.HasCheckConstraint("CK_assignments_response",
            """
            "Response" IN ('PENDING', 'CONFIRMED', 'DECLINED')
                AND ("MemberId" IS NOT NULL OR "Response" = 'PENDING')
            """));
        TeamScheduling.RequiredText(assignment, "Id", "TeamId", "EventId", "PositionId", "Response");
        assignment.Property<string>("EventId").UseCollation("C");
        assignment.Property<string>("MemberId").HasColumnType("text");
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
