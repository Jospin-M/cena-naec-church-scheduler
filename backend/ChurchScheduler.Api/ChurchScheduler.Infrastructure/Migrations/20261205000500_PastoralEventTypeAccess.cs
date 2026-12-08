using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Infrastructure;
using Microsoft.EntityFrameworkCore.Migrations;

namespace ChurchScheduler.Infrastructure.Migrations;

[DbContext(typeof(SchedulingDbContext))]
[Migration("20261205000500_PastoralEventTypeAccess")]
public sealed class PastoralEventTypeAccess : Migration
{
    /// <summary>Enforces new assignments of Thursday of Transformation against the acting member's stored team role.</summary>
    protected override void Up(MigrationBuilder migrationBuilder) => migrationBuilder.Sql("""
        CREATE FUNCTION can_assign_thursday_event(team_id text, editor_id text)
        RETURNS boolean LANGUAGE plpgsql AS $$
        BEGIN
            IF team_id IS DISTINCT FROM 'pastoral' OR editor_id IS NULL THEN
                RETURN false;
            END IF;

            PERFORM 1 FROM team_members
            WHERE "TeamId" = team_id AND "MemberId" = editor_id AND "Role" = 'LEADER'
            FOR SHARE;
            RETURN FOUND;
        END;
        $$;

        CREATE FUNCTION enforce_thursday_event_access()
        RETURNS trigger LANGUAGE plpgsql AS $$
        BEGIN
            IF TG_OP = 'UPDATE' THEN
                IF NEW."Title" IS NOT DISTINCT FROM OLD."Title"
                    AND NEW."TeamId" IS NOT DISTINCT FROM OLD."TeamId" THEN
                    RETURN NEW;
                END IF;
            END IF;

            IF lower(regexp_replace(NEW."Title", '^[[:space:]]+|[[:space:]]+$', '', 'g') COLLATE "C") =
                    'thursday of transformation'
                AND NOT can_assign_thursday_event(NEW."TeamId", nullif(current_setting('cena.event_editor_id', true), '')) THEN
                RAISE EXCEPTION 'Only Pastoral team leaders may assign Thursday of Transformation'
                    USING ERRCODE = '42501';
            END IF;
            RETURN NEW;
        END;
        $$;

        CREATE TRIGGER enforce_thursday_event_access
        BEFORE INSERT OR UPDATE OF "Title", "TeamId" ON events
        FOR EACH ROW EXECUTE FUNCTION enforce_thursday_event_access();
        """);

    /// <summary>Removes the event authorization trigger and its functions.</summary>
    protected override void Down(MigrationBuilder migrationBuilder) => migrationBuilder.Sql("""
        DROP TRIGGER enforce_thursday_event_access ON events;
        DROP FUNCTION enforce_thursday_event_access();
        DROP FUNCTION can_assign_thursday_event(text, text);
        """);

    /// <summary>Reuses the unchanged EF entity mappings.</summary>
    protected override void BuildTargetModel(ModelBuilder modelBuilder) => UpcomingEventsIndex.BuildIndexedModel(modelBuilder);
}
