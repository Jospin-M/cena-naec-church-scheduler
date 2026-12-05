using ChurchScheduler.Application;

namespace ChurchScheduler.Api;

internal static class TeamSchedulingEndpoints
{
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
    }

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

    private static async Task<IResult> AddPositionAsync(
        string teamId, PositionRequest request, ITeamScheduling scheduling, CancellationToken ct)
    {
        if (!ValidId(request.Id) || string.IsNullOrWhiteSpace(request.Name))
        {
            return Results.BadRequest();
        }

        var position = new TeamPosition(teamId, request.Id!, request.Name.Trim());
        return Write(await scheduling.AddPositionAsync(position, ct), Results.Json(position, statusCode: 201));
    }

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

    internal static bool ValidId(string? value) => !string.IsNullOrEmpty(value)
        && value.All(character => char.IsAsciiLetterOrDigit(character) || character is '-' or '_');

    internal static IResult Read<T>(T? value) where T : class =>
        value is null ? Results.NotFound() : Results.Ok(value);

    internal static IResult Write(SchedulingResult result, IResult success) => result switch
    {
        SchedulingResult.Saved => success,
        SchedulingResult.Missing => Results.NotFound(),
        SchedulingResult.Conflict => Results.Conflict(),
        _ => throw new ArgumentOutOfRangeException(nameof(result))
    };

    internal sealed record MemberRequest(string? Name, string? Role);
    internal sealed record PositionRequest(string? Id, string? Name);
    internal sealed record AvailabilityRequest(string? Status);
}
