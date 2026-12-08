using Microsoft.EntityFrameworkCore;

namespace ChurchScheduler.Infrastructure;

public static class DevelopmentSchedulingSeed
{
    /// <summary>Inserts fictional scheduling data in a transaction and preserves existing rows on reruns.</summary>
    public static async Task ApplyAsync(SchedulingDbContext database, CancellationToken cancellationToken = default)
    {
        await using var transaction = await database.Database.BeginTransactionAsync(cancellationToken);
        await database.Database.ExecuteSqlRawAsync("""
            MERGE teams WITH (HOLDLOCK) AS target
            USING (VALUES ('worship', 'Worship team', 'Music and production for Sunday services'),
                   ('welcome', 'Welcome team', 'Hospitality and guest support'),
                   ('pastoral', 'Pastoral team', 'Pastoral care and Thursday gatherings')) AS source ([Id], [Name], [Description])
            ON target.[Id] = source.[Id]
            WHEN NOT MATCHED THEN INSERT ([Id], [Name], [Description]) VALUES (source.[Id], source.[Name], source.[Description]);

            MERGE team_members WITH (HOLDLOCK) AS target
            USING (VALUES ('worship', 'leader-1', 'Alex Leader', 'LEADER'),
                   ('worship', 'member-1', 'Sam Member', 'MEMBER'),
                   ('worship', 'member-2', 'Jordan Lee', 'MEMBER'),
                   ('worship', 'member-3', 'Taylor Brooks', 'MEMBER'),
                   ('welcome', 'member-1', 'Sam Member', 'MEMBER'),
                   ('welcome', 'member-4', 'Casey Morgan', 'LEADER'),
                   ('pastoral', 'pastoral-leader', 'Morgan Pastor', 'LEADER'),
                   ('pastoral', 'pastoral-member', 'Jamie Member', 'MEMBER')) AS source ([TeamId], [MemberId], [Name], [Role])
            ON target.[TeamId] = source.[TeamId] AND target.[MemberId] = source.[MemberId]
            WHEN NOT MATCHED THEN INSERT ([TeamId], [MemberId], [Name], [Role]) VALUES (source.[TeamId], source.[MemberId], source.[Name], source.[Role]);

            MERGE team_positions WITH (HOLDLOCK) AS target
            USING (VALUES ('worship', 'vocalist', 'Vocalist'), ('worship', 'keys', 'Keyboard'),
                   ('worship', 'sound', 'Sound technician'), ('welcome', 'greeter', 'Greeter'), ('pastoral', 'host', 'Host')) AS source ([TeamId], [Id], [Name])
            ON target.[TeamId] = source.[TeamId] AND target.[Id] = source.[Id]
            WHEN NOT MATCHED THEN INSERT ([TeamId], [Id], [Name]) VALUES (source.[TeamId], source.[Id], source.[Name]);

            ;WITH schedules AS (
                SELECT * FROM (VALUES ('service-1', 'worship', 'Sunday service', 6, 10, 'PUBLISHED', 'Main sanctuary'),
                       ('service-2', 'worship', 'Sunday service', 13, 10, 'DRAFT', 'Main sanctuary'),
                       ('service-3', 'worship', 'Sunday service', 20, 10, 'PUBLISHED', 'Main sanctuary'),
                       ('service-4', 'worship', 'Sunday service', 27, 10, 'PUBLISHED', 'Main sanctuary'),
                       ('service-5', 'worship', 'Sunday service', 34, 10, 'PUBLISHED', 'Main sanctuary'),
                       ('rehearsal-1', 'worship', 'Worship rehearsal', 3, 19, 'CANCELLED', 'Rehearsal room'),
                       ('welcome-1', 'welcome', 'Sunday welcome', 6, 9, 'PUBLISHED', 'Main lobby')) AS s(id, team, title, day_offset, start_hour, status, location)
            ), local_times AS (
                SELECT *, DATEADD(hour, start_hour, DATEADD(day, 7 + day_offset,
                    CAST(DATETRUNC(iso_week, CAST(SYSDATETIMEOFFSET() AT TIME ZONE 'Mountain Standard Time' AS date)) AS datetime2))) AS starts_local
                FROM schedules
            ), instants AS (
                SELECT *, starts_local AT TIME ZONE 'Mountain Standard Time' AS starts_at,
                    DATEADD(minute, 90, starts_local) AT TIME ZONE 'Mountain Standard Time' AS ends_at
                FROM local_times
            )
            INSERT INTO events ([Id], [TeamId], [Title], [StartsAt], [EndsAt], [StartOffsetMinutes],
                                [EndOffsetMinutes], [TimeZoneId], [Status], [Location])
            SELECT id, team, title, SWITCHOFFSET(starts_at, '+00:00'), SWITCHOFFSET(ends_at, '+00:00'),
                   DATEPART(tzoffset, starts_at), DATEPART(tzoffset, ends_at), 'America/Edmonton', status, location
            FROM instants
            WHERE NOT EXISTS (SELECT 1 FROM events WITH (UPDLOCK, HOLDLOCK) WHERE [Id] = instants.id);

            MERGE event_availability WITH (HOLDLOCK) AS target
            USING (VALUES ('worship', 'service-1', 'member-1', 'AVAILABLE'),
                   ('worship', 'service-1', 'member-3', 'UNAVAILABLE'),
                   ('worship', 'service-2', 'member-2', 'AVAILABLE')) AS source ([TeamId], [EventId], [MemberId], [Status])
            ON target.[TeamId] = source.[TeamId] AND target.[EventId] = source.[EventId] AND target.[MemberId] = source.[MemberId]
            WHEN NOT MATCHED THEN INSERT ([TeamId], [EventId], [MemberId], [Status]) VALUES (source.[TeamId], source.[EventId], source.[MemberId], source.[Status]);

            MERGE assignments WITH (HOLDLOCK) AS target
            USING (VALUES ('assignment-1', 'worship', 'service-1', 'vocalist', 'member-1', 'PENDING'),
                   ('assignment-2', 'worship', 'service-1', 'vocalist', NULL, 'PENDING'),
                   ('assignment-3', 'worship', 'service-1', 'keys', 'member-2', 'CONFIRMED'),
                   ('assignment-4', 'worship', 'service-1', 'sound', 'member-3', 'DECLINED'),
                   ('assignment-5', 'welcome', 'welcome-1', 'greeter', 'member-1', 'CONFIRMED'),
                   ('assignment-6', 'worship', 'service-3', 'vocalist', 'member-1', 'PENDING'),
                   ('assignment-7', 'worship', 'service-4', 'vocalist', 'member-1', 'PENDING'),
                   ('assignment-8', 'worship', 'service-5', 'vocalist', 'member-1', 'PENDING')) AS source ([Id], [TeamId], [EventId], [PositionId], [MemberId], [Response])
            ON target.[Id] = source.[Id]
            WHEN NOT MATCHED THEN INSERT ([Id], [TeamId], [EventId], [PositionId], [MemberId], [Response]) VALUES (source.[Id], source.[TeamId], source.[EventId], source.[PositionId], source.[MemberId], source.[Response]);
            """, cancellationToken);
        await transaction.CommitAsync(cancellationToken);
    }
}
