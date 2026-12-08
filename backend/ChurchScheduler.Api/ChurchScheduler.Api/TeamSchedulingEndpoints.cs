using ChurchScheduler.Application;

namespace ChurchScheduler.Api;

internal static class TeamSchedulingEndpoints
{
    /// <summary>Registers the roster, position, and event availability routes.</summary>
    internal static void MapTeamScheduling(this WebApplication app)
    {
        var team = app.MapGroup("/teams/{teamId}");
        team.MapGet("/members", async (string teamId, ITeamScheduling scheduling, CancellationToken ct) =>
            Read(await scheduling.ListMembersAsync(teamId, ct)));
        team.MapPut("/members/{memberId}", SaveMemberAsync);
        team.MapGet("/positions", async (string teamId, ITeamScheduling scheduling, CancellationToken ct) =>
            Read(await scheduling.ListPositionsAsync(teamId, ct)));
        team.MapPost("/positions", AddPositionAsync);
        team.MapGet("/events/{eventId}/availability",
            async (string teamId, string eventId, ITeamScheduling scheduling, CancellationToken ct) =>
                Read(await scheduling.ListAvailabilityAsync(teamId, eventId, ct)));
        team.MapPut("/events/{eventId}/availability/{memberId}", SaveAvailabilityAsync);
        team.MapDelete("/events/{eventId}/availability/{memberId}",
            async (string teamId, string eventId, string memberId, ITeamScheduling scheduling, CancellationToken ct) =>
                Write(await scheduling.ClearAvailabilityAsync(teamId, eventId, memberId, ct), Results.NoContent()));
    }

    /// <summary>Validates and saves the member's name and role within the team.</summary>
    private static async Task<IResult> SaveMemberAsync(
        string teamId, string memberId, MemberRequest request, ITeamScheduling scheduling, CancellationToken ct)
    {
        if (!ValidId(memberId) || string.IsNullOrWhiteSpace(request.Name)
            || request.Role is not ("LEADER" or "MEMBER"))
        {
            return Results.BadRequest();
        }

        var member = new TeamMember(teamId, memberId, request.Name.Trim(), request.Role);
        return Write(await scheduling.SaveMemberAsync(member, ct), Results.Ok(member));
    }

    /// <summary>Validates and creates a named position for the team.</summary>
    private static async Task<IResult> AddPositionAsync(
        string teamId, PositionRequest request, ITeamScheduling scheduling, CancellationToken ct)
    {
        if (string.IsNullOrWhiteSpace(request.Name)
            || (request.Id is not null && !Guid.TryParseExact(request.Id, "D", out _)))
        {
            return Results.BadRequest();
        }

        var position = new TeamPosition(teamId, request.Id?.ToLowerInvariant() ?? Guid.NewGuid().ToString(), request.Name.Trim());
        return Write(await scheduling.AddPositionAsync(position, ct), Results.Json(position, statusCode: 201));
    }

    /// <summary>Validates and saves the member's declaration for the specified event.</summary>
    private static async Task<IResult> SaveAvailabilityAsync(
        string teamId, string eventId, string memberId, AvailabilityRequest request, ITeamScheduling scheduling,
        CancellationToken ct)
    {
        if (request.Status is not ("AVAILABLE" or "UNAVAILABLE"))
        {
            return Results.BadRequest();
        }

        var availability = new EventAvailability(teamId, eventId, memberId, request.Status);
        return Write(await scheduling.SaveAvailabilityAsync(availability, ct), Results.Ok(availability));
    }

    /// <summary>Checks that an identifier contains only ASCII letters, digits, hyphens, or underscores.</summary>
    internal static bool ValidId(string? value) => !string.IsNullOrEmpty(value)
        && value.All(character => char.IsAsciiLetterOrDigit(character) || character is '-' or '_');

    /// <summary>Returns a successful read response or a not-found response for a missing resource.</summary>
    internal static IResult Read<T>(T? value) where T : class =>
        value is null ? Results.NotFound() : Results.Ok(value);

    /// <summary>Maps a scheduling write outcome to its HTTP status.</summary>
    internal static IResult Write(SchedulingResult result, IResult success) => result switch
    {
        SchedulingResult.Saved => success,
        SchedulingResult.Missing => Results.NotFound(),
        SchedulingResult.Conflict => Results.Conflict(),
        SchedulingResult.Forbidden => Results.StatusCode(StatusCodes.Status403Forbidden),
        _ => throw new ArgumentOutOfRangeException(nameof(result))
    };

    internal sealed record MemberRequest(string? Name, string? Role);
    internal sealed record PositionRequest(string? Id, string? Name);
    internal sealed record AvailabilityRequest(string? Status);
}
