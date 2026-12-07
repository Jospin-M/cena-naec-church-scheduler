using Microsoft.EntityFrameworkCore;

namespace ChurchScheduler.Infrastructure;

public static class DevelopmentSchedulingSeed
{
    /// <summary>Inserts fictional scheduling data in a transaction and preserves existing rows on reruns.</summary>
    public static async Task ApplyAsync(SchedulingDbContext database, CancellationToken cancellationToken = default)
    {
        await using var transaction = await database.Database.BeginTransactionAsync(cancellationToken);
        await database.Database.ExecuteSqlRawAsync("""
            INSERT INTO teams ("Id", "Name", "Description")
            VALUES ('worship', 'Worship team', 'Music and production for Sunday services'),
                   ('welcome', 'Welcome team', 'Hospitality and guest support')
            ON CONFLICT DO NOTHING;

            INSERT INTO team_members ("TeamId", "MemberId", "Name", "Role")
            VALUES ('worship', 'leader-1', 'Alex Leader', 'LEADER'),
                   ('worship', 'member-1', 'Sam Member', 'MEMBER'),
                   ('worship', 'member-2', 'Jordan Lee', 'MEMBER'),
                   ('worship', 'member-3', 'Taylor Brooks', 'MEMBER'),
                   ('welcome', 'member-1', 'Sam Member', 'MEMBER'),
                   ('welcome', 'member-4', 'Casey Morgan', 'LEADER')
            ON CONFLICT DO NOTHING;

            INSERT INTO team_positions ("TeamId", "Id", "Name")
            VALUES ('worship', 'vocalist', 'Vocalist'), ('worship', 'keys', 'Keyboard'),
                   ('worship', 'sound', 'Sound technician'), ('welcome', 'greeter', 'Greeter')
            ON CONFLICT DO NOTHING;

            WITH schedules(id, team, title, day_offset, start_hour, status, location) AS (
                VALUES ('service-1', 'worship', 'Sunday service', 6, 10, 'PUBLISHED', 'Main sanctuary'),
                       ('service-2', 'worship', 'Sunday service', 13, 10, 'DRAFT', 'Main sanctuary'),
                       ('service-3', 'worship', 'Sunday service', 20, 10, 'PUBLISHED', 'Main sanctuary'),
                       ('service-4', 'worship', 'Sunday service', 27, 10, 'PUBLISHED', 'Main sanctuary'),
                       ('service-5', 'worship', 'Sunday service', 34, 10, 'PUBLISHED', 'Main sanctuary'),
                       ('rehearsal-1', 'worship', 'Worship rehearsal', 3, 19, 'CANCELLED', 'Rehearsal room'),
                       ('welcome-1', 'welcome', 'Sunday welcome', 6, 9, 'PUBLISHED', 'Main lobby')
            ), local_times AS (
                SELECT *, date_trunc('week', now() AT TIME ZONE 'America/Edmonton')
                    + make_interval(days => 7 + day_offset, hours => start_hour) AS starts_local
                FROM schedules
            ), instants AS (
                SELECT *, starts_local AT TIME ZONE 'America/Edmonton' AS starts_at,
                    (starts_local + interval '90 minutes') AT TIME ZONE 'America/Edmonton' AS ends_at
                FROM local_times
            )
            INSERT INTO events ("Id", "TeamId", "Title", "StartsAt", "EndsAt", "StartOffsetMinutes",
                                "EndOffsetMinutes", "TimeZoneId", "Status", "Location")
            SELECT id, team, title, starts_at, ends_at,
                   extract(epoch FROM starts_local - (starts_at AT TIME ZONE 'UTC')) / 60,
                   extract(epoch FROM starts_local + interval '90 minutes' - (ends_at AT TIME ZONE 'UTC')) / 60,
                   'America/Edmonton', status, location
            FROM instants
            ON CONFLICT DO NOTHING;

            INSERT INTO event_availability ("TeamId", "EventId", "MemberId", "Status")
            VALUES ('worship', 'service-1', 'member-1', 'AVAILABLE'),
                   ('worship', 'service-1', 'member-3', 'UNAVAILABLE'),
                   ('worship', 'service-2', 'member-2', 'AVAILABLE')
            ON CONFLICT DO NOTHING;

            INSERT INTO assignments ("Id", "TeamId", "EventId", "PositionId", "MemberId", "Response")
            VALUES ('assignment-1', 'worship', 'service-1', 'vocalist', 'member-1', 'PENDING'),
                   ('assignment-2', 'worship', 'service-1', 'vocalist', NULL, 'PENDING'),
                   ('assignment-3', 'worship', 'service-1', 'keys', 'member-2', 'CONFIRMED'),
                   ('assignment-4', 'worship', 'service-1', 'sound', 'member-3', 'DECLINED'),
                   ('assignment-5', 'welcome', 'welcome-1', 'greeter', 'member-1', 'CONFIRMED'),
                   ('assignment-6', 'worship', 'service-3', 'vocalist', 'member-1', 'PENDING'),
                   ('assignment-7', 'worship', 'service-4', 'vocalist', 'member-1', 'PENDING'),
                   ('assignment-8', 'worship', 'service-5', 'vocalist', 'member-1', 'PENDING')
            ON CONFLICT DO NOTHING;
            """, cancellationToken);
        await transaction.CommitAsync(cancellationToken);
    }
}
