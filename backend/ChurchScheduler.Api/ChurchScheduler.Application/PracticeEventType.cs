namespace ChurchScheduler.Application;

/// <summary>Identifies the event type reserved for leaders of the Worship team.</summary>
public static class PracticeEventType
{
    public const string TeamId = "worship";

    /// <summary>Detects the reserved event title regardless of case or surrounding whitespace.</summary>
    public static bool Matches(string title) => string.Equals(title.Trim(), "Practice", StringComparison.OrdinalIgnoreCase);
}
