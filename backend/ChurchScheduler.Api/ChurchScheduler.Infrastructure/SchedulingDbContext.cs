using ChurchScheduler.Domain;
using Microsoft.EntityFrameworkCore;

namespace ChurchScheduler.Infrastructure;

public sealed class SchedulingDbContext(DbContextOptions<SchedulingDbContext> options) : DbContext(options)
{
    internal DbSet<Team> Teams => Set<Team>();
    internal DbSet<EventRow> Events => Set<EventRow>();

    /// <summary>Configures the SQL Server table mappings, constraints, indexes, and event concurrency token.</summary>
    protected override void OnModelCreating(ModelBuilder modelBuilder)
    {
        modelBuilder.HasDefaultSchema("dbo");
        modelBuilder.Entity<Team>(team =>
        {
            team.ToTable("teams");
            team.HasKey(item => item.Id);
            team.Property(item => item.Id).HasMaxLength(128);
            team.Property(item => item.Description);
            team.Property(item => item.Name).IsRequired();
        });

        modelBuilder.Entity<EventRow>(scheduledEvent =>
        {
            scheduledEvent.ToTable("events", table =>
            {
                table.HasCheckConstraint("CK_events_duration", "[EndsAt] > [StartsAt]");
                table.HasTrigger("enforce_thursday_event_access");
            });
            scheduledEvent.HasKey(item => item.Id);
            scheduledEvent.Property(item => item.Version).IsRowVersion();
            scheduledEvent.Property(item => item.Status).HasConversion<string>();
            scheduledEvent.HasOne<Team>().WithMany().HasForeignKey(item => item.TeamId)
                .OnDelete(DeleteBehavior.Restrict);
            scheduledEvent.Property(item => item.Id).HasMaxLength(128);
            scheduledEvent.Property(item => item.TeamId).HasMaxLength(128);
            scheduledEvent.HasIndex(item => item.TeamId);
            scheduledEvent.HasIndex(item => new { item.TeamId, item.StartsAt, item.Id });
        });
        SqlServerSchedulingModel.ConfigureTeam(modelBuilder);
        SqlServerSchedulingModel.ConfigureAssignments(modelBuilder);
        SqlServerIdentityModel.Configure(modelBuilder);
        foreach (var property in modelBuilder.Model.GetEntityTypes()
            .SelectMany(entity => entity.GetProperties()).Where(property => property.ClrType == typeof(string)))
        {
            property.SetCollation("Latin1_General_100_BIN2");
        }
    }
}

internal sealed class EventRow
{
    public required string Id { get; init; }
    public required string TeamId { get; init; }
    public required string Title { get; set; }
    public DateTimeOffset StartsAt { get; set; }
    public DateTimeOffset EndsAt { get; set; }
    public short StartOffsetMinutes { get; set; }
    public short EndOffsetMinutes { get; set; }
    public required string TimeZoneId { get; set; }
    public Event.EventStatus Status { get; set; }
    public string? Description { get; set; }
    public string? Location { get; set; }
    public byte[] Version { get; private set; } = [];

    /// <summary>Restores the original offsets and time-zone identifier when mapping a database row to an event.</summary>
    public Event ToDomain() => new(
        Id, TeamId, Title,
        StartsAt.ToOffset(TimeSpan.FromMinutes(StartOffsetMinutes)),
        EndsAt.ToOffset(TimeSpan.FromMinutes(EndOffsetMinutes)),
        TimeZoneInfo.FindSystemTimeZoneById(TimeZoneId), Status, Description, Location);

    /// <summary>Maps the event to UTC instants and stores the original offsets and time-zone identifier separately.</summary>
    public static EventRow FromDomain(Event item) => new()
    {
        Id = item.Id,
        TeamId = item.TeamId,
        Title = item.Title,
        StartsAt = item.StartsAt.ToUniversalTime(),
        EndsAt = item.EndsAt.ToUniversalTime(),
        StartOffsetMinutes = (short)item.StartsAt.Offset.TotalMinutes,
        EndOffsetMinutes = (short)item.EndsAt.Offset.TotalMinutes,
        TimeZoneId = item.TimeZone.Id,
        Status = item.Status,
        Description = item.Description,
        Location = item.Location
    };
}
