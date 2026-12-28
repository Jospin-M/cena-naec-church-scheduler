namespace ChurchScheduler.Application;

public sealed record TeamMember(string TeamId, string MemberId, string Name, string Role);
public sealed record TeamPosition(string TeamId, string Id, string Name);
public sealed record EventAvailability(string TeamId, string EventId, string MemberId, string Status);

public enum SchedulingResult
{
    Saved,
    Missing,
    Conflict,
    Forbidden
}

public interface ITeamScheduling
{
    /// <summary>Returns the team's roster, or null when the team is missing.</summary>
    Task<IReadOnlyList<TeamMember>?> ListMembersAsync(string teamId, CancellationToken ct);
    /// <summary>Returns the team's positions, or null when the team is missing.</summary>
    Task<IReadOnlyList<TeamPosition>?> ListPositionsAsync(string teamId, CancellationToken ct);
    /// <summary>Adds or updates a membership within its team.</summary>
    Task<SchedulingResult> SaveMemberAsync(TeamMember member, CancellationToken ct, bool canManageLeaders = true);
    /// <summary>Adds a position and reports a conflict for a duplicate ID or name within the team.</summary>
    Task<SchedulingResult> AddPositionAsync(TeamPosition position, CancellationToken ct);
    /// <summary>Returns declarations for the specified event, or null when the event is missing from the team.</summary>
    Task<IReadOnlyList<EventAvailability>?> ListAvailabilityAsync(string teamId, string eventId, CancellationToken ct);
    /// <summary>Records or replaces a team member's declaration for an existing event.</summary>
    Task<SchedulingResult> SaveAvailabilityAsync(EventAvailability availability, CancellationToken ct);
    /// <summary>Clears a member's declaration on an existing event.</summary>
    Task<SchedulingResult> ClearAvailabilityAsync(string teamId, string eventId, string memberId, CancellationToken ct);
}
