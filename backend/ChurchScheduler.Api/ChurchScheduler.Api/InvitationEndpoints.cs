using ChurchScheduler.Application;

namespace ChurchScheduler.Api;

internal static class InvitationEndpoints
{
    internal static void MapInvitations(this RouteGroupBuilder api)
    {
        api.MapPost("/teams/{teamId}/invitations", IssueAsync);
        api.MapDelete("/teams/{teamId}/invitations/{invitationId:guid}", RevokeAsync);
        api.MapPost("/invitations/redeem", RedeemAsync);
    }

    private static async Task<IResult> IssueAsync(
        string teamId, IssueRequest request, HttpContext http, ISchedulingIdentity identities,
        ITeamInvitations invitations, CancellationToken ct)
    {
        if (!TeamSchedulingEndpoints.ValidId(teamId) || !TeamSchedulingEndpoints.ValidId(request.MemberId)
            || request.RecipientObjectId is null || request.RecipientObjectId == Guid.Empty)
        {
            return Results.BadRequest();
        }
        if (SchedulingAuthentication.ReadIdentity(http.User) is not { } actor)
        {
            return Results.Forbid();
        }

        var userId = await identities.GetOrCreateUserAsync(actor, ct);
        var recipient = actor with { ObjectId = request.RecipientObjectId.Value };
        var (result, invitation) = await invitations.IssueAsync(teamId, request.MemberId!, recipient, userId, ct);
        http.Response.Headers.CacheControl = "no-store";
        return TeamSchedulingEndpoints.Write(result, Results.Json(invitation, statusCode: 201));
    }

    private static async Task<IResult> RevokeAsync(
        string teamId, Guid invitationId, HttpContext http, ISchedulingIdentity identities,
        ITeamInvitations invitations, CancellationToken ct)
    {
        if (SchedulingAuthentication.ReadIdentity(http.User) is not { } actor)
        {
            return Results.Forbid();
        }
        var userId = await identities.GetOrCreateUserAsync(actor, ct);
        return TeamSchedulingEndpoints.Write(
            await invitations.RevokeAsync(teamId, invitationId, userId, ct), Results.NoContent());
    }

    private static async Task<IResult> RedeemAsync(
        RedeemRequest request, HttpContext http, ITeamInvitations invitations, CancellationToken ct)
    {
        if (request.Token is not { Length: 64 } token || !token.All(Uri.IsHexDigit))
        {
            return Results.BadRequest();
        }
        if (SchedulingAuthentication.ReadIdentity(http.User) is not { } recipient)
        {
            return Results.Forbid();
        }

        var result = await invitations.RedeemAsync(token.ToUpperInvariant(), recipient, ct);
        return TeamSchedulingEndpoints.Write(result, Results.NoContent());
    }

    private sealed record IssueRequest(string? MemberId, Guid? RecipientObjectId);
    private sealed record RedeemRequest(string? Token);
}
