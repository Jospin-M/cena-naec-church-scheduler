namespace ChurchScheduler.Application;

/// <summary>The event type reserved for Pastoral team leaders.</summary>
public static class ThursdayEventType
{
    /// <summary>Detects the reserved event title regardless of case or surrounding whitespace.</summary>
    public static bool Matches(string title) =>
        string.Equals(title.Trim(), "Thursday of Transformation", StringComparison.OrdinalIgnoreCase);
}
