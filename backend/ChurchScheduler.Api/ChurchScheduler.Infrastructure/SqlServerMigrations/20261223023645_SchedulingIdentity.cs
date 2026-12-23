using System;
using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace ChurchScheduler.Infrastructure.SqlServerMigrations
{
    /// <inheritdoc />
    public partial class SchedulingIdentity : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.AddColumn<Guid>(
                name: "OrganizationId",
                schema: "dbo",
                table: "teams",
                type: "uniqueidentifier",
                nullable: true);

            migrationBuilder.CreateTable(
                name: "organizations",
                schema: "dbo",
                columns: table => new
                {
                    Id = table.Column<Guid>(type: "uniqueidentifier", nullable: false),
                    Name = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2")
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_organizations", x => x.Id);
                });

            migrationBuilder.CreateTable(
                name: "scheduling_users",
                schema: "dbo",
                columns: table => new
                {
                    Id = table.Column<Guid>(type: "uniqueidentifier", nullable: false),
                    TenantId = table.Column<Guid>(type: "uniqueidentifier", nullable: false),
                    ObjectId = table.Column<Guid>(type: "uniqueidentifier", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_scheduling_users", x => x.Id);
                });

            migrationBuilder.CreateTable(
                name: "organization_admins",
                schema: "dbo",
                columns: table => new
                {
                    OrganizationId = table.Column<Guid>(type: "uniqueidentifier", nullable: false),
                    UserId = table.Column<Guid>(type: "uniqueidentifier", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_organization_admins", x => new { x.OrganizationId, x.UserId });
                    table.ForeignKey(
                        name: "FK_organization_admins_organizations_OrganizationId",
                        column: x => x.OrganizationId,
                        principalSchema: "dbo",
                        principalTable: "organizations",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Cascade);
                    table.ForeignKey(
                        name: "FK_organization_admins_scheduling_users_UserId",
                        column: x => x.UserId,
                        principalSchema: "dbo",
                        principalTable: "scheduling_users",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Cascade);
                });

            migrationBuilder.CreateTable(
                name: "team_users",
                schema: "dbo",
                columns: table => new
                {
                    TeamId = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2"),
                    MemberId = table.Column<string>(type: "nvarchar(128)", maxLength: 128, nullable: false, collation: "Latin1_General_100_BIN2"),
                    UserId = table.Column<Guid>(type: "uniqueidentifier", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_team_users", x => new { x.TeamId, x.MemberId });
                    table.ForeignKey(
                        name: "FK_team_users_scheduling_users_UserId",
                        column: x => x.UserId,
                        principalSchema: "dbo",
                        principalTable: "scheduling_users",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Cascade);
                    table.ForeignKey(
                        name: "FK_team_users_team_members_TeamId_MemberId",
                        columns: x => new { x.TeamId, x.MemberId },
                        principalSchema: "dbo",
                        principalTable: "team_members",
                        principalColumns: new[] { "TeamId", "MemberId" },
                        onDelete: ReferentialAction.Cascade);
                });

            migrationBuilder.CreateIndex(
                name: "IX_teams_OrganizationId",
                schema: "dbo",
                table: "teams",
                column: "OrganizationId");

            migrationBuilder.CreateIndex(
                name: "IX_organization_admins_UserId",
                schema: "dbo",
                table: "organization_admins",
                column: "UserId");

            migrationBuilder.CreateIndex(
                name: "IX_scheduling_users_TenantId_ObjectId",
                schema: "dbo",
                table: "scheduling_users",
                columns: new[] { "TenantId", "ObjectId" },
                unique: true);

            migrationBuilder.CreateIndex(
                name: "IX_team_users_TeamId_UserId",
                schema: "dbo",
                table: "team_users",
                columns: new[] { "TeamId", "UserId" },
                unique: true);

            migrationBuilder.CreateIndex(
                name: "IX_team_users_UserId",
                schema: "dbo",
                table: "team_users",
                column: "UserId");

            migrationBuilder.AddForeignKey(
                name: "FK_teams_organizations_OrganizationId",
                schema: "dbo",
                table: "teams",
                column: "OrganizationId",
                principalSchema: "dbo",
                principalTable: "organizations",
                principalColumn: "Id",
                onDelete: ReferentialAction.Restrict);
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropForeignKey(
                name: "FK_teams_organizations_OrganizationId",
                schema: "dbo",
                table: "teams");

            migrationBuilder.DropTable(
                name: "organization_admins",
                schema: "dbo");

            migrationBuilder.DropTable(
                name: "team_users",
                schema: "dbo");

            migrationBuilder.DropTable(
                name: "organizations",
                schema: "dbo");

            migrationBuilder.DropTable(
                name: "scheduling_users",
                schema: "dbo");

            migrationBuilder.DropIndex(
                name: "IX_teams_OrganizationId",
                schema: "dbo",
                table: "teams");

            migrationBuilder.DropColumn(
                name: "OrganizationId",
                schema: "dbo",
                table: "teams");
        }
    }
}
