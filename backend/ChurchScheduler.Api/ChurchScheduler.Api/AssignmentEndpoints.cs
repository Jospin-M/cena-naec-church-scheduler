using ChurchScheduler.Application;

namespace ChurchScheduler.Api;

internal static class AssignmentEndpoints
{
    internal static void MapAssignments(this WebApplication app)
    {
        var assignments = app.MapGroup("/teams/{teamId}/events/{eventId}/assignments");
        assignments.MapPost("", CreateAsync);
        assignments.MapPut("/{id}/assignee", ReassignAsync);
        assignments.MapPut("/{id}/response", RespondAsync);
    }

    private static async Task<IResult> CreateAsync(
        string teamId, string eventId, CreateRequest request, IAssignmentScheduling scheduling, CancellationToken ct)
    {
        if (!TeamSchedulingEndpoints.ValidId(request.PositionId)
            || (request.MemberId is not null && !TeamSchedulingEndpoints.ValidId(request.MemberId)))
        {
            return Results.BadRequest();
        }

        var (result, assignment) = await scheduling.CreateAsync(teamId, eventId, request.PositionId!, request.MemberId, ct);
        return TeamSchedulingEndpoints.Write(result, Results.Json(assignment, statusCode: 201));
    }

    private static async Task<IResult> ReassignAsync(
        string teamId, string eventId, string id, AssigneeRequest request, IAssignmentScheduling scheduling,
        CancellationToken ct)
    {
        if (request.MemberId is not null && !TeamSchedulingEndpoints.ValidId(request.MemberId))
        {
            return Results.BadRequest();
        }

        return TeamSchedulingEndpoints.Write(
            await scheduling.ReassignAsync(teamId, eventId, id, request.MemberId, ct), Results.NoContent());
    }

    private static async Task<IResult> RespondAsync(
        string teamId, string eventId, string id, ResponseRequest request, IAssignmentScheduling scheduling,
        CancellationToken ct)
    {
        if (!TeamSchedulingEndpoints.ValidId(request.MemberId)
            || request.Response is not ("CONFIRMED" or "DECLINED"))
        {
            return Results.BadRequest();
        }

        return TeamSchedulingEndpoints.Write(
            await scheduling.RespondAsync(teamId, eventId, id, request.MemberId!, request.Response, ct), Results.NoContent());
    }

    internal sealed record CreateRequest(string? PositionId, string? MemberId);
    internal sealed record AssigneeRequest([property: System.Text.Json.Serialization.JsonRequired] string? MemberId);
    internal sealed record ResponseRequest(string? MemberId, string? Response);
}
