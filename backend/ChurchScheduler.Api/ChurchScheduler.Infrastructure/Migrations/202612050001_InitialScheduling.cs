using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Infrastructure;
using Microsoft.EntityFrameworkCore.Migrations;

namespace ChurchScheduler.Infrastructure.Migrations;

[DbContext(typeof(SchedulingDbContext))]
[Migration("20261205000100_InitialScheduling")]
public sealed class InitialScheduling : Migration
{
    /// <summary>Creates the initial team and event tables, constraints, and team lookup index.</summary>
    protected override void Up(MigrationBuilder migrationBuilder)
    {
        migrationBuilder.CreateTable("teams", table => new
        {
            Id = table.Column<string>("text", nullable: false),
            Name = table.Column<string>("text", nullable: false),
            Description = table.Column<string>("text", nullable: true)
        }, constraints: table => table.PrimaryKey("PK_teams", row => row.Id));

        migrationBuilder.CreateTable("events", table => new
        {
            Id = table.Column<string>("text", nullable: false, collation: "C"),
            TeamId = table.Column<string>("text", nullable: false),
            Title = table.Column<string>("text", nullable: false),
            StartsAt = table.Column<DateTimeOffset>("timestamp with time zone", nullable: false),
            EndsAt = table.Column<DateTimeOffset>("timestamp with time zone", nullable: false),
            StartOffsetMinutes = table.Column<short>("smallint", nullable: false),
            EndOffsetMinutes = table.Column<short>("smallint", nullable: false),
            TimeZoneId = table.Column<string>("text", nullable: false),
            Status = table.Column<string>("text", nullable: false),
            Description = table.Column<string>("text", nullable: true),
            Location = table.Column<string>("text", nullable: true)
        }, constraints: table =>
        {
            table.PrimaryKey("PK_events", row => row.Id);
            table.ForeignKey("FK_events_teams_TeamId", row => row.TeamId, "teams", "Id",
                onDelete: ReferentialAction.Restrict);
            table.CheckConstraint("CK_events_duration", "\"EndsAt\" > \"StartsAt\"");
        });

        migrationBuilder.CreateIndex("IX_events_TeamId", "events", "TeamId");
    }

    /// <summary>Drops events before teams to respect their foreign key.</summary>
    protected override void Down(MigrationBuilder migrationBuilder)
    {
        migrationBuilder.DropTable("events");
        migrationBuilder.DropTable("teams");
    }

    /// <summary>Describes the schema after the initial scheduling migration.</summary>
    protected override void BuildTargetModel(ModelBuilder modelBuilder) =>
        BuildInitialModel(modelBuilder);

    /// <summary>Defines the frozen EF Core model for the initial migration.</summary>
    internal static void BuildInitialModel(ModelBuilder modelBuilder)
    {
        modelBuilder.HasAnnotation("ProductVersion", "10.0.15")
            .HasAnnotation("Relational:MaxIdentifierLength", 63);
        modelBuilder.UseIdentityByDefaultColumns();

        modelBuilder.Entity("ChurchScheduler.Domain.Team", team =>
        {
            team.Property<string>("Id").HasColumnType("text");
            team.Property<string>("Name").IsRequired().HasColumnType("text");
            team.Property<string>("Description").HasColumnType("text");
            team.HasKey("Id");
            team.ToTable("teams");
        });

        modelBuilder.Entity("ChurchScheduler.Infrastructure.EventRow", scheduledEvent =>
        {
            scheduledEvent.Property<string>("Id").HasColumnType("text").UseCollation("C");
            scheduledEvent.Property<string>("TeamId").IsRequired().HasColumnType("text");
            scheduledEvent.Property<string>("Title").IsRequired().HasColumnType("text");
            scheduledEvent.Property<DateTimeOffset>("StartsAt").HasColumnType("timestamp with time zone");
            scheduledEvent.Property<DateTimeOffset>("EndsAt").HasColumnType("timestamp with time zone");
            scheduledEvent.Property<short>("StartOffsetMinutes").HasColumnType("smallint");
            scheduledEvent.Property<short>("EndOffsetMinutes").HasColumnType("smallint");
            scheduledEvent.Property<string>("TimeZoneId").IsRequired().HasColumnType("text");
            scheduledEvent.Property<string>("Status").IsRequired().HasColumnType("text");
            scheduledEvent.Property<string>("Description").HasColumnType("text");
            scheduledEvent.Property<string>("Location").HasColumnType("text");
            scheduledEvent.Property<uint>("Version").IsRowVersion().HasColumnType("xid").HasColumnName("xmin");
            scheduledEvent.HasKey("Id");
            scheduledEvent.HasIndex("TeamId");
            scheduledEvent.ToTable("events", table =>
                table.HasCheckConstraint("CK_events_duration", "\"EndsAt\" > \"StartsAt\""));
            scheduledEvent.HasOne("ChurchScheduler.Domain.Team").WithMany().HasForeignKey("TeamId")
                .OnDelete(DeleteBehavior.Restrict).IsRequired();
        });
    }
}
