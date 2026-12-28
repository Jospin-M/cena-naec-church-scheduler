using ChurchScheduler.Application;

namespace ChurchScheduler.Api;

internal static class AssignmentEndpoints
{
    /// <summary>Registers assignment reads and writes and the member schedule route.</summary>
    internal static void MapAssignments(this WebApplication app)
    {
        var assignments = app.MapGroup("/teams/{teamId}/events/{eventId}/assignments");
        assignments.MapGet("", async (string teamId, string eventId, ISchedulingQueries queries, CancellationToken ct) =>
            TeamSchedulingEndpoints.Read(await queries.ListAssignmentsAsync(teamId, eventId, ct)));
        assignments.MapPost("", CreateAsync);
        assignments.MapPut("/{id}/assignee", ReassignAsync);
        assignments.MapPut("/{id}/response", RespondAsync);
        app.MapGet("/members/{memberId}/schedule",
            async (string memberId, ISchedulingQueries queries, CancellationToken ct) =>
            {
                var schedule = await queries.ListMemberScheduleAsync(memberId, ct);
                return ScheduleResponse(schedule);
            });
    }

    internal static IResult ScheduleResponse(IReadOnlyList<MemberScheduleEntry> schedule) =>
        Results.Ok(schedule.Select(row => new { Event = EventResponse.From(row.Event), row.Assignment }).ToArray());

    /// <summary>Validates the requested position and assignee and creates a pending slot.</summary>
    internal static async Task<IResult> CreateAsync(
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

    /// <summary>Changes or clears the slot's assignee using the submitted member ID.</summary>
    internal static async Task<IResult> ReassignAsync(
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

    /// <summary>Validates and submits a confirmation or decline for the specified assignee.</summary>
    internal static async Task<IResult> RespondAsync(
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
