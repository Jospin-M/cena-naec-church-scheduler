using ChurchScheduler.Application;
using Microsoft.AspNetCore.Authorization;

namespace ChurchScheduler.Api;

internal static class SecuredEventEditorEndpoints
{
    internal static Task<IResult> CreateAsync(
        string teamId, EventEndpoints.EditorRequest request, HttpContext http, ISchedulingIdentity identities,
        IAuthorizationService authorization, IEventEditor editor, TimeProvider clock, CancellationToken ct) =>
        SaveAsync(teamId, null, request, http, identities, authorization, editor, clock, ct);

    internal static Task<IResult> UpdateAsync(
        string teamId, string eventId, EventEndpoints.EditorRequest request, HttpContext http,
        ISchedulingIdentity identities, IAuthorizationService authorization, IEventEditor editor,
        TimeProvider clock, CancellationToken ct) =>
        SaveAsync(teamId, eventId, request, http, identities, authorization, editor, clock, ct);

    private static async Task<IResult> SaveAsync(
        string teamId, string? eventId, EventEndpoints.EditorRequest request, HttpContext http,
        ISchedulingIdentity identities, IAuthorizationService authorization, IEventEditor editor,
        TimeProvider clock, CancellationToken ct)
    {
        if (!TeamSchedulingEndpoints.ValidId(teamId)
            || eventId is not null && !TeamSchedulingEndpoints.ValidId(eventId))
        {
            return Results.NotFound();
        }

        var identity = SchedulingAuthentication.ReadIdentity(http.User);
        if (identity is null)
        {
            return Results.Forbid();
        }
        var userId = await identities.GetOrCreateUserAsync(identity.Value, ct);
        var team = await identities.GetTeamAccessAsync(teamId, userId, ct);
        if (team is null || !(await authorization.AuthorizeAsync(
            http.User, team, ManageTeamEvents.Requirement)).Succeeded)
        {
            return Results.Forbid();
        }

        return await EventEndpoints.SaveEditorAsync(team.TeamId, eventId, request, team.MemberId, editor, clock, ct);
    }
}
