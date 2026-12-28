using ChurchScheduler.Application;
using ChurchScheduler.Domain;
using Microsoft.AspNetCore.Authorization;

namespace ChurchScheduler.Api;

internal static class SecuredSchedulingEndpoints
{
    internal static void MapSecuredScheduling(this RouteGroupBuilder api, bool includeAddressLookup)
    {
        api.MapGet("/teams", ListTeamsAsync);
        api.MapGet("/me", CurrentUserAsync);
        api.MapPost("/organizations/{organizationId:guid}/teams", CreateTeamAsync);
        api.MapGet("/me/schedule", OwnScheduleAsync);

        var team = api.MapGroup("/teams/{teamId}").AddEndpointFilter(LoadTeamAccessAsync);
        team.MapGet("", TeamEndpoints.GetAsync);
        team.MapGet("/events", ListEventsAsync);
        team.MapGet("/events/{eventId}", GetEventAsync);
        team.MapGet("/members", async (string teamId, ITeamScheduling scheduling, CancellationToken ct) =>
            TeamSchedulingEndpoints.Read(await scheduling.ListMembersAsync(teamId, ct)));
        team.MapGet("/positions", async (string teamId, ITeamScheduling scheduling, CancellationToken ct) =>
            TeamSchedulingEndpoints.Read(await scheduling.ListPositionsAsync(teamId, ct)));
        team.MapGet("/events/{eventId}/availability/me", GetOwnAvailabilityAsync);
        team.MapPut("/events/{eventId}/availability/me", SaveOwnAvailabilityAsync);
        team.MapDelete("/events/{eventId}/availability/me", ClearOwnAvailabilityAsync);
        team.MapPut("/events/{eventId}/assignments/{id}/response", RespondAsync);

        var manager = team.MapGroup("").AddEndpointFilter(RequireManagerAsync);
        manager.MapPost("/events", EventEndpoints.CreateAsync);
        manager.MapPut("/events/{eventId}", EventEndpoints.UpdateAsync);
        manager.MapPost("/events/{eventId}/publish", EventEndpoints.PublishAsync);
        manager.MapPost("/events/{eventId}/unpublish", EventEndpoints.UnpublishAsync);
        manager.MapPost("/events/{eventId}/cancel", EventEndpoints.CancelAsync);
        manager.MapDelete("/events/{eventId}", EventEndpoints.DeleteAsync);
        manager.MapPut("/members/{memberId}", SaveMemberAsync);
        manager.MapPost("/positions", TeamSchedulingEndpoints.AddPositionAsync);
        manager.MapGet("/events/{eventId}/availability",
            async (string teamId, string eventId, ITeamScheduling scheduling, CancellationToken ct) =>
                TeamSchedulingEndpoints.Read(await scheduling.ListAvailabilityAsync(teamId, eventId, ct)));

        var assignments = manager.MapGroup("/events/{eventId}/assignments");
        assignments.MapGet("", async (string teamId, string eventId, ISchedulingQueries queries, CancellationToken ct) =>
            TeamSchedulingEndpoints.Read(await queries.ListAssignmentsAsync(teamId, eventId, ct)));
        assignments.MapPost("", AssignmentEndpoints.CreateAsync);
        assignments.MapPut("/{id}/assignee", AssignmentEndpoints.ReassignAsync);

        if (includeAddressLookup)
        {
            manager.MapPost("/event-addresses/suggestions", GooglePlacesAddresses.SuggestAsync);
            manager.MapPost("/event-addresses/resolve", GooglePlacesAddresses.ResolveAsync);
        }
    }

    private static async ValueTask<object?> LoadTeamAccessAsync(EndpointFilterInvocationContext invocation, EndpointFilterDelegate next)
    {
        var http = invocation.HttpContext;
        if (http.Request.RouteValues["teamId"] is not string teamId || !TeamSchedulingEndpoints.ValidId(teamId))
        {
            return Results.NotFound();
        }

        var identities = http.RequestServices.GetRequiredService<ISchedulingIdentity>();
        var userId = await GetUserIdAsync(http, identities, http.RequestAborted);
        var access = await identities.GetTeamAccessAsync(teamId, userId, http.RequestAborted);
        if (access?.CanReadTeam != true)
        {
            return Results.Forbid();
        }
        http.Items[typeof(TeamAccess)] = access;
        return await next(invocation);
    }

    private static async ValueTask<object?> RequireManagerAsync(
        EndpointFilterInvocationContext invocation, EndpointFilterDelegate next)
    {
        var http = invocation.HttpContext;
        var authorization = http.RequestServices.GetRequiredService<IAuthorizationService>();
        return (await authorization.AuthorizeAsync(http.User, Access(http), ManageTeamEvents.Requirement)).Succeeded
            ? await next(invocation)
            : Results.Forbid();
    }

    private static TeamAccess Access(HttpContext http) => (TeamAccess)http.Items[typeof(TeamAccess)]!;

    private static Task<Guid> GetUserIdAsync(HttpContext http, ISchedulingIdentity identities, CancellationToken ct) =>
        identities.GetOrCreateUserAsync(SchedulingAuthentication.ReadIdentity(http.User)!.Value, ct);

    private static async Task<IResult> ListTeamsAsync(HttpContext http, ISchedulingIdentity identities, CancellationToken ct)
    {
        var userId = await GetUserIdAsync(http, identities, ct);
        var teams = await identities.ListAccessibleTeamsAsync(userId, ct);
        return Results.Ok(teams.Select(TeamResponse.From).ToArray());
    }

    private static async Task<IResult> CurrentUserAsync(
        HttpContext http, ISchedulingIdentity identities, CancellationToken ct)
    {
        var userId = await GetUserIdAsync(http, identities, ct);
        var teams = await identities.ListAccessibleTeamsAsync(userId, ct);
        var memberships = new List<object>();
        foreach (var team in teams)
        {
            if (await identities.GetTeamAccessAsync(team.Id, userId, ct) is { CanReadTeam: true } access)
            {
                memberships.Add(new
                {
                    TeamId = team.Id,
                    TeamName = team.Name,
                    access.MemberId,
                    CanManage = access.CanManageEvents
                });
            }
        }

        return Results.Ok(new { UserId = userId, Teams = memberships });
    }

    private static async Task<IResult> CreateTeamAsync(
        Guid organizationId, CreateTeamRequest? request, HttpContext http, ISchedulingIdentity identities, CancellationToken ct)
    {
        if (request is null || !TeamSchedulingEndpoints.ValidId(request.Id) || string.IsNullOrWhiteSpace(request.Name))
        {
            return Results.BadRequest();
        }
        var userId = await GetUserIdAsync(http, identities, ct);
        var team = new Team(request.Id!, request.Name, request.Description);
        var result = await identities.CreateOrganizationTeamAsync(organizationId, userId, team, ct);
        return TeamSchedulingEndpoints.Write(result, Results.Created($"/teams/{team.Id}", TeamResponse.From(team)));
    }

    private static async Task<IResult> ListEventsAsync(
        string teamId, bool? upcoming, HttpContext http, ListTeamEvents events, CancellationToken ct)
    {
        var snapshot = await events.ExecuteAsync(teamId, upcoming == true, ct);
        if (snapshot is null)
        {
            return Results.NotFound();
        }
        var canManageEvents = Access(http).CanManageEvents;
        return Results.Ok(snapshot.Where(item => canManageEvents || item.Status == Event.EventStatus.PUBLISHED)
            .Select(EventResponse.From).ToArray());
    }

    private static async Task<IResult> GetEventAsync(
        string teamId, string eventId, HttpContext http, GetEvent events, CancellationToken ct)
    {
        var item = await events.ExecuteAsync(teamId, eventId, ct);
        return item is not null && (Access(http).CanManageEvents || item.Status == Event.EventStatus.PUBLISHED)
            ? Results.Ok(EventResponse.From(item))
            : Results.NotFound();
    }

    private static Task<IResult> SaveMemberAsync(
        string teamId, string memberId, TeamSchedulingEndpoints.MemberRequest request, HttpContext http,
        ITeamScheduling scheduling, CancellationToken ct) =>
        TeamSchedulingEndpoints.SaveMemberCoreAsync(teamId, memberId, request, scheduling, ct, Access(http).IsOrganizationAdmin);

    private static async Task<IResult> OwnScheduleAsync(
        HttpContext http, ISchedulingIdentity identities, ISchedulingQueries queries, CancellationToken ct)
    {
        var userId = await GetUserIdAsync(http, identities, ct);
        return AssignmentEndpoints.ScheduleResponse(await queries.ListOwnScheduleAsync(userId, ct));
    }

    private static async Task<IResult> GetOwnAvailabilityAsync(
        string teamId, string eventId, HttpContext http, ITeamScheduling scheduling, CancellationToken ct)
    {
        if (Access(http).MemberId is not { } memberId)
        {
            return Results.Forbid();
        }
        var records = await scheduling.ListAvailabilityAsync(teamId, eventId, ct);
        return records is null
            ? Results.NotFound()
            : Results.Ok(records.Where(item => item.MemberId == memberId).ToArray());
    }

    private static Task<IResult> SaveOwnAvailabilityAsync(
        string teamId, string eventId, TeamSchedulingEndpoints.AvailabilityRequest request, HttpContext http,
        ITeamScheduling scheduling, CancellationToken ct) =>
        Access(http).MemberId is { } memberId
            ? TeamSchedulingEndpoints.SaveAvailabilityAsync(teamId, eventId, memberId, request, scheduling, ct)
            : Task.FromResult(Results.Forbid());

    private static async Task<IResult> ClearOwnAvailabilityAsync(
        string teamId, string eventId, HttpContext http, ITeamScheduling scheduling, CancellationToken ct) =>
        Access(http).MemberId is { } memberId
            ? TeamSchedulingEndpoints.Write(
                await scheduling.ClearAvailabilityAsync(teamId, eventId, memberId, ct), Results.NoContent())
            : Results.Forbid();

    private static Task<IResult> RespondAsync(
        string teamId, string eventId, string id, AssignmentEndpoints.ResponseRequest request, HttpContext http,
        IAssignmentScheduling scheduling, CancellationToken ct) =>
        Access(http).MemberId is { } memberId
            ? AssignmentEndpoints.RespondAsync(teamId, eventId, id, request with { MemberId = memberId }, scheduling, ct)
            : Task.FromResult(Results.Forbid());
}
