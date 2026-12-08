using Microsoft.EntityFrameworkCore.Infrastructure;
using Microsoft.EntityFrameworkCore.Migrations;

namespace ChurchScheduler.Infrastructure.SqlServerMigrations;

/// <summary>Converts formerly cancelled events to unpublished drafts without removing their data.</summary>
[DbContext(typeof(SchedulingDbContext))]
[Migration("20261208090000_RemoveCancelledEvents")]
public sealed class RemoveCancelledEvents : Migration
{
    /// <inheritdoc />
    protected override void Up(MigrationBuilder migrationBuilder) =>
        migrationBuilder.Sql("UPDATE dbo.events SET [Status] = N'DRAFT' WHERE [Status] = N'CANCELLED';");

    /// <inheritdoc />
    protected override void Down(MigrationBuilder migrationBuilder)
    {
        // Drafts remain valid in the previous schema and retain their existing data.
    }
}
