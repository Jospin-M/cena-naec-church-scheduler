using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Infrastructure;

namespace ChurchScheduler.Infrastructure.Migrations;

[DbContext(typeof(SchedulingDbContext))]
public sealed class SchedulingModelSnapshot : ModelSnapshot
{
    /// <summary>Describes the latest migrated scheduling schema for EF Core model comparisons.</summary>
    protected override void BuildModel(ModelBuilder modelBuilder) =>
        UpcomingEventsIndex.BuildIndexedModel(modelBuilder);
}
