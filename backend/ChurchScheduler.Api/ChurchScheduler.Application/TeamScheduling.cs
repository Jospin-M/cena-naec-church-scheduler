namespace ChurchScheduler.Application;

public sealed record TeamMember(string TeamId, string MemberId, string Name, string Role);
public sealed record TeamPosition(string TeamId, string Id, string Name);
public sealed record EventAvailability(string TeamId, string EventId, string MemberId, string Status);

public enum SchedulingResult
{
    Saved,
    Missing,
    Conflict
}

public interface ITeamScheduling
{
    Task<IReadOnlyList<TeamMember>?> ListMembersAsync(string teamId, CancellationToken ct);
    Task<IReadOnlyList<TeamPosition>?> ListPositionsAsync(string teamId, CancellationToken ct);
    Task<SchedulingResult> SaveMemberAsync(TeamMember member, CancellationToken ct);
    Task<SchedulingResult> AddPositionAsync(TeamPosition position, CancellationToken ct);
    Task<IReadOnlyList<EventAvailability>?> ListAvailabilityAsync(string teamId, string eventId, CancellationToken ct);
    Task<SchedulingResult> SaveAvailabilityAsync(EventAvailability availability, CancellationToken ct);
}
