using ChurchScheduler.Application;
using ChurchScheduler.Domain;

namespace ChurchScheduler.Api;

internal static class TeamEndpoints
{
    internal static async Task<IResult> CreateAsync(
        CreateTeamRequest? request, TeamOperations teams, CancellationToken cancellationToken)
    {
        if (request is null || string.IsNullOrWhiteSpace(request.Id) || string.IsNullOrWhiteSpace(request.Name)
            || !request.Id.All(character => char.IsAsciiLetterOrDigit(character) || character is '-' or '_'))
        {
            return Results.Problem(
                "A team name and ID are required. Use only ASCII letters, digits, hyphens, or underscores in the ID.",
                statusCode: 400);
        }

        var team = await teams.CreateAsync(request.Id, request.Name, request.Description, cancellationToken);
        return team is null
            ? Results.Problem("A team with this ID already exists.", statusCode: 409)
            : Results.Created($"/teams/{Uri.EscapeDataString(team.Id)}", TeamResponse.From(team));
    }

    internal static async Task<IResult> GetAsync(
        string teamId, TeamOperations teams, CancellationToken cancellationToken)
    {
        var team = await teams.GetAsync(teamId, cancellationToken);
        return team is null ? Results.NotFound() : Results.Ok(TeamResponse.From(team));
    }

    internal static async Task<IResult> ListAsync(TeamOperations teams, CancellationToken cancellationToken)
    {
        var snapshot = await teams.ListAsync(cancellationToken);
        return Results.Ok(snapshot.Select(TeamResponse.From).ToArray());
    }
}

public sealed record CreateTeamRequest(string? Id, string? Name, string? Description = null);

public sealed record TeamResponse(string Id, string Name, string? Description)
{
    internal static TeamResponse From(Team team) => new(team.Id, team.Name, team.Description);
}
