using System;
using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace ChurchScheduler.Infrastructure.SqlServerMigrations
{
    /// <inheritdoc />
    public partial class InitialSqlServerScheduling : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.EnsureSchema(
                name: "dbo");

            migrationBuilder.CreateTable(
                name: "teams",
                schema: "dbo",
                columns: table => new
                {
                    Id = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2"),
                    Name = table.Column<string>(type: "nvarchar(max)", nullable: false, collation: "Latin1_General_100_BIN2"),
                    Description = table.Column<string>(type: "nvarchar(max)", nullable: true, collation: "Latin1_General_100_BIN2")
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_teams", x => x.Id);
                });

            migrationBuilder.CreateTable(
                name: "events",
                schema: "dbo",
                columns: table => new
                {
                    Id = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2"),
                    TeamId = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2"),
                    Title = table.Column<string>(type: "nvarchar(max)", nullable: false, collation: "Latin1_General_100_BIN2"),
                    StartsAt = table.Column<DateTimeOffset>(type: "datetimeoffset", nullable: false),
                    EndsAt = table.Column<DateTimeOffset>(type: "datetimeoffset", nullable: false),
                    StartOffsetMinutes = table.Column<short>(type: "smallint", nullable: false),
                    EndOffsetMinutes = table.Column<short>(type: "smallint", nullable: false),
                    TimeZoneId = table.Column<string>(type: "nvarchar(max)", nullable: false, collation: "Latin1_General_100_BIN2"),
                    Status = table.Column<string>(type: "nvarchar(max)", nullable: false),
                    Description = table.Column<string>(type: "nvarchar(max)", nullable: true, collation: "Latin1_General_100_BIN2"),
                    Location = table.Column<string>(type: "nvarchar(max)", nullable: true, collation: "Latin1_General_100_BIN2"),
                    Version = table.Column<byte[]>(type: "rowversion", rowVersion: true, nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_events", x => x.Id);
                    table.UniqueConstraint("AK_events_TeamId_Id", x => new { x.TeamId, x.Id });
                    table.CheckConstraint("CK_events_duration", "[EndsAt] > [StartsAt]");
                    table.ForeignKey(
                        name: "FK_events_teams_TeamId",
                        column: x => x.TeamId,
                        principalSchema: "dbo",
                        principalTable: "teams",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Restrict);
                });

            migrationBuilder.CreateTable(
                name: "team_members",
                schema: "dbo",
                columns: table => new
                {
                    TeamId = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2"),
                    MemberId = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2"),
                    Name = table.Column<string>(type: "nvarchar(max)", nullable: false, collation: "Latin1_General_100_BIN2"),
                    Role = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2")
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_team_members", x => new { x.TeamId, x.MemberId });
                    table.CheckConstraint("CK_team_members_role", "\"Role\" IN ('LEADER', 'MEMBER')");
                    table.ForeignKey(
                        name: "FK_team_members_teams_TeamId",
                        column: x => x.TeamId,
                        principalSchema: "dbo",
                        principalTable: "teams",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Restrict);
                });

            migrationBuilder.CreateTable(
                name: "team_positions",
                schema: "dbo",
                columns: table => new
                {
                    TeamId = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2"),
                    Id = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2"),
                    Name = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2")
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_team_positions", x => new { x.TeamId, x.Id });
                    table.ForeignKey(
                        name: "FK_team_positions_teams_TeamId",
                        column: x => x.TeamId,
                        principalSchema: "dbo",
                        principalTable: "teams",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Restrict);
                });

            migrationBuilder.CreateTable(
                name: "event_availability",
                schema: "dbo",
                columns: table => new
                {
                    TeamId = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2"),
                    EventId = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2"),
                    MemberId = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2"),
                    Status = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2")
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_event_availability", x => new { x.TeamId, x.EventId, x.MemberId });
                    table.CheckConstraint("CK_event_availability_status", "\"Status\" IN ('AVAILABLE', 'UNAVAILABLE')");
                    table.ForeignKey(
                        name: "FK_event_availability_events_TeamId_EventId",
                        columns: x => new { x.TeamId, x.EventId },
                        principalSchema: "dbo",
                        principalTable: "events",
                        principalColumns: new[] { "TeamId", "Id" },
                        onDelete: ReferentialAction.Restrict);
                    table.ForeignKey(
                        name: "FK_event_availability_team_members_TeamId_MemberId",
                        columns: x => new { x.TeamId, x.MemberId },
                        principalSchema: "dbo",
                        principalTable: "team_members",
                        principalColumns: new[] { "TeamId", "MemberId" },
                        onDelete: ReferentialAction.Restrict);
                });

            migrationBuilder.CreateTable(
                name: "assignments",
                schema: "dbo",
                columns: table => new
                {
                    Id = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2"),
                    TeamId = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2"),
                    EventId = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2"),
                    PositionId = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2"),
                    MemberId = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: true, collation: "Latin1_General_100_BIN2"),
                    Response = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2")
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_assignments", x => x.Id);
                    table.CheckConstraint("CK_assignments_response", "\"Response\" IN ('PENDING', 'CONFIRMED', 'DECLINED')\n    AND (\"MemberId\" IS NOT NULL OR \"Response\" = 'PENDING')");
                    table.ForeignKey(
                        name: "FK_assignments_events_TeamId_EventId",
                        columns: x => new { x.TeamId, x.EventId },
                        principalSchema: "dbo",
                        principalTable: "events",
                        principalColumns: new[] { "TeamId", "Id" },
                        onDelete: ReferentialAction.Restrict);
                    table.ForeignKey(
                        name: "FK_assignments_team_members_TeamId_MemberId",
                        columns: x => new { x.TeamId, x.MemberId },
                        principalSchema: "dbo",
                        principalTable: "team_members",
                        principalColumns: new[] { "TeamId", "MemberId" },
                        onDelete: ReferentialAction.Restrict);
                    table.ForeignKey(
                        name: "FK_assignments_team_positions_TeamId_PositionId",
                        columns: x => new { x.TeamId, x.PositionId },
                        principalSchema: "dbo",
                        principalTable: "team_positions",
                        principalColumns: new[] { "TeamId", "Id" },
                        onDelete: ReferentialAction.Restrict);
                });

            migrationBuilder.CreateIndex(
                name: "IX_assignments_TeamId_EventId",
                schema: "dbo",
                table: "assignments",
                columns: new[] { "TeamId", "EventId" });

            migrationBuilder.CreateIndex(
                name: "IX_assignments_TeamId_MemberId",
                schema: "dbo",
                table: "assignments",
                columns: new[] { "TeamId", "MemberId" });

            migrationBuilder.CreateIndex(
                name: "IX_assignments_TeamId_PositionId",
                schema: "dbo",
                table: "assignments",
                columns: new[] { "TeamId", "PositionId" });

            migrationBuilder.CreateIndex(
                name: "IX_event_availability_TeamId_MemberId",
                schema: "dbo",
                table: "event_availability",
                columns: new[] { "TeamId", "MemberId" });

            migrationBuilder.CreateIndex(
                name: "IX_events_TeamId",
                schema: "dbo",
                table: "events",
                column: "TeamId");

            migrationBuilder.CreateIndex(
                name: "IX_events_TeamId_StartsAt_Id",
                schema: "dbo",
                table: "events",
                columns: new[] { "TeamId", "StartsAt", "Id" });

            migrationBuilder.CreateIndex(
                name: "IX_team_positions_TeamId_Name",
                schema: "dbo",
                table: "team_positions",
                columns: new[] { "TeamId", "Name" },
                unique: true);

            migrationBuilder.Sql("""
                EXEC(N'
                CREATE TRIGGER dbo.enforce_thursday_event_access ON dbo.events
                AFTER INSERT, UPDATE
                AS
                BEGIN
                    SET NOCOUNT ON;
                    DECLARE @whitespace nvarchar(32) = NCHAR(9) + NCHAR(10) + NCHAR(11) + NCHAR(12) + NCHAR(13)
                        + NCHAR(32) + NCHAR(133) + NCHAR(160) + NCHAR(5760) + NCHAR(8192) + NCHAR(8193)
                        + NCHAR(8194) + NCHAR(8195) + NCHAR(8196) + NCHAR(8197) + NCHAR(8198) + NCHAR(8199)
                        + NCHAR(8200) + NCHAR(8201) + NCHAR(8202) + NCHAR(8232) + NCHAR(8233)
                        + NCHAR(8239) + NCHAR(8287) + NCHAR(12288);
                    IF EXISTS (
                        SELECT 1 FROM inserted AS i
                        LEFT JOIN deleted AS d ON d.[Id] = i.[Id]
                        WHERE LOWER(TRIM(@whitespace FROM i.[Title]) COLLATE Latin1_General_100_CI_AS)
                              = N''thursday of transformation''
                          AND (d.[Id] IS NULL OR d.[TeamId] <> i.[TeamId]
                              OR d.[Title] <> i.[Title] OR DATALENGTH(d.[Title]) <> DATALENGTH(i.[Title]))
                          AND (i.[TeamId] <> N''pastoral'' OR NOT EXISTS (
                              SELECT 1 FROM dbo.team_members AS member WITH (HOLDLOCK)
                              WHERE member.[TeamId] = i.[TeamId] AND member.[Role] = N''LEADER''
                                AND member.[MemberId] = TRY_CONVERT(nvarchar(4000), SESSION_CONTEXT(N''cena.event_editor_id''))
                          ))
                    )
                        THROW 51001, ''Only Pastoral team leaders may assign Thursday of Transformation'', 1;
                END;');
                """);
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropTable(
                name: "assignments",
                schema: "dbo");

            migrationBuilder.DropTable(
                name: "event_availability",
                schema: "dbo");

            migrationBuilder.DropTable(
                name: "team_positions",
                schema: "dbo");

            migrationBuilder.DropTable(
                name: "events",
                schema: "dbo");

            migrationBuilder.DropTable(
                name: "team_members",
                schema: "dbo");

            migrationBuilder.DropTable(
                name: "teams",
                schema: "dbo");
        }
    }
}
