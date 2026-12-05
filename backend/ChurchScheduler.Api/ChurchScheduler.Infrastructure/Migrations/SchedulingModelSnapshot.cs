using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Infrastructure;

namespace ChurchScheduler.Infrastructure.Migrations;

[DbContext(typeof(SchedulingDbContext))]
public sealed class SchedulingModelSnapshot : ModelSnapshot
{
    protected override void BuildModel(ModelBuilder modelBuilder)
    {
        InitialScheduling.BuildInitialModel(modelBuilder);
        TeamScheduling.Configure(modelBuilder, snapshot: true);
        Assignments.Configure(modelBuilder, snapshot: true);
    }
}
