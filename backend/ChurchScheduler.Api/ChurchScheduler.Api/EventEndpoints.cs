using ChurchScheduler.Application;

namespace ChurchScheduler.Api;

internal static class EventEndpoints
{
    internal static async Task<IResult> CreateAsync(
        string teamId, CreateEventRequest? request, CreateEvent createEvent, CancellationToken cancellationToken)
    {
        if (request is null || string.IsNullOrWhiteSpace(request.Title)
            || request.StartsAt is not { } startsAt || request.EndsAt is not { } endsAt)
        {
            return Results.Problem("Title, start time, and end time are required.", statusCode: 400);
        }

        if (string.IsNullOrWhiteSpace(request.TimeZoneId)
            || !TimeZoneInfo.TryFindSystemTimeZoneById(request.TimeZoneId, out var timeZone))
        {
            return Results.Problem("A recognized time zone ID is required.", statusCode: 400);
        }

        try
        {
            var scheduledEvent = await createEvent.ExecuteAsync(
                teamId, request.Title, startsAt, endsAt, timeZone,
                request.Description, request.Location, cancellationToken);
            var location = $"/teams/{Uri.EscapeDataString(teamId)}/events/{scheduledEvent.Id}";
            return Results.Created(location, EventResponse.From(scheduledEvent));
        }
        catch (ArgumentException error)
        {
            return Results.Problem(error.Message, statusCode: 400);
        }
    }
}
