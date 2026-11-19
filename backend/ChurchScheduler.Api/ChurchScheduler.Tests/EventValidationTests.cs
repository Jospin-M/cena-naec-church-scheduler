using ChurchScheduler.Domain;
using Microsoft.VisualStudio.TestTools.UnitTesting;

[assembly: Parallelize(Scope = ExecutionScope.MethodLevel)]

namespace ChurchScheduler.Tests;

[TestClass]
public sealed class EventValidationTests
{
    private static readonly DateTimeOffset Start = new(2026, 11, 22, 9, 0, 0, TimeSpan.FromHours(-7));

    [TestMethod]
    public void ConstructorAcceptsPositiveInterval()
    {
        var end = Start.AddHours(1);
        var scheduledEvent = Create(end);

        Assert.AreEqual(end, scheduledEvent.EndsAt);
    }

    [TestMethod]
    public void ConstructorRejectsEqualInstantsWithDifferentOffsets() =>
        Assert.ThrowsExactly<ArgumentException>(() => Create(Start.ToOffset(TimeSpan.FromHours(-6))));

    [TestMethod]
    public void ConstructorRejectsEndBeforeStart() =>
        Assert.ThrowsExactly<ArgumentException>(() => Create(Start.AddMinutes(-1)));

    private static Event Create(DateTimeOffset end) =>
        new("event-1", "ushers", "Service", Start, end, TimeZoneInfo.Utc, Event.EventStatus.DRAFT, null, null);
}
