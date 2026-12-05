using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Infrastructure;
using Microsoft.EntityFrameworkCore.Migrations;

namespace ChurchScheduler.Infrastructure.Migrations;

[DbContext(typeof(SchedulingDbContext))]
[Migration("20261205000400_UpcomingEventsIndex")]
public sealed class UpcomingEventsIndex : Migration
{
    protected override void Up(MigrationBuilder migrationBuilder) =>
        migrationBuilder.CreateIndex("IX_events_TeamId_StartsAt_Id", "events", ["TeamId", "StartsAt", "Id"]);

    protected override void Down(MigrationBuilder migrationBuilder) =>
        migrationBuilder.DropIndex("IX_events_TeamId_StartsAt_Id", "events");

    protected override void BuildTargetModel(ModelBuilder modelBuilder) => BuildIndexedModel(modelBuilder);

    internal static void BuildIndexedModel(ModelBuilder modelBuilder)
    {
        InitialScheduling.BuildInitialModel(modelBuilder);
        TeamScheduling.Configure(modelBuilder, snapshot: true);
        Assignments.Configure(modelBuilder, snapshot: true);
        modelBuilder.Entity(typeof(EventRow).FullName!).HasIndex("TeamId", "StartsAt", "Id");
    }
}
