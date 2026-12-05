using ChurchScheduler.Application;
using ChurchScheduler.Domain;

namespace ChurchScheduler.Api;

internal static class EventEndpoints
{
    internal static async Task<IResult> CreateAsync(
        string teamId, EventWriteRequest? request, CreateEvent createEvent, CancellationToken cancellationToken)
    {
        if (ReadRequest(request) is not { } input)
        {
            return InvalidRequest();
        }

        var scheduledEvent = await createEvent.ExecuteAsync(
            teamId, input.Title, input.StartsAt, input.EndsAt, input.TimeZone,
            input.Description, input.Location, cancellationToken);
        if (scheduledEvent is null)
        {
            return Results.NotFound();
        }

        var location = $"/teams/{Uri.EscapeDataString(teamId)}/events/{scheduledEvent.Id}";
        return Results.Created(location, EventResponse.From(scheduledEvent));
    }

    internal static async Task<IResult> GetAsync(
        string teamId, string eventId, GetEvent getEvent, CancellationToken cancellationToken)
    {
        var scheduledEvent = await getEvent.ExecuteAsync(teamId, eventId, cancellationToken);
        return scheduledEvent is null ? Results.NotFound() : Results.Ok(EventResponse.From(scheduledEvent));
    }

    internal static async Task<IResult> ListAsync(
        string teamId, bool? upcoming, ListTeamEvents listEvents, CancellationToken cancellationToken)
    {
        var events = await listEvents.ExecuteAsync(teamId, upcoming == true, cancellationToken);
        return events is null ? Results.NotFound() : Results.Ok(events.Select(EventResponse.From).ToArray());
    }

    internal static async Task<IResult> UpdateAsync(
        string teamId, string eventId, EventWriteRequest? request, UpdateEvent updateEvent,
        CancellationToken cancellationToken)
    {
        if (ReadRequest(request) is not { } input)
        {
            return InvalidRequest();
        }

        var result = await updateEvent.ExecuteAsync(
            teamId, eventId, input.Title, input.StartsAt, input.EndsAt, input.TimeZone,
            input.Description, input.Location, cancellationToken);
        if (result.Conflict)
        {
            return Results.Problem("The event was cancelled or changed during the update.", statusCode: 409);
        }

        return result.Event is null ? Results.NotFound() : Results.Ok(EventResponse.From(result.Event));
    }

    internal static Task<IResult> PublishAsync(
        string teamId, string eventId, ChangeEventStatus change, CancellationToken cancellationToken) =>
        TransitionAsync(teamId, eventId, Event.EventStatus.PUBLISHED, change, cancellationToken);

    internal static Task<IResult> CancelAsync(
        string teamId, string eventId, ChangeEventStatus change, CancellationToken cancellationToken) =>
        TransitionAsync(teamId, eventId, Event.EventStatus.CANCELLED, change, cancellationToken);

    private static async Task<IResult> TransitionAsync(
        string teamId, string eventId, Event.EventStatus status, ChangeEventStatus change,
        CancellationToken cancellationToken)
    {
        var result = await change.ExecuteAsync(teamId, eventId, status, cancellationToken);
        if (result.Conflict)
        {
            return Results.Problem("The event changed or the transition is invalid.", statusCode: 409);
        }

        return result.Event is null ? Results.NotFound() : Results.Ok(EventResponse.From(result.Event));
    }

    private static ValidatedRequest? ReadRequest(EventWriteRequest? request)
    {
        if (request is null || string.IsNullOrWhiteSpace(request.Title)
            || request.StartsAt is not { } startsAt || request.EndsAt is not { } endsAt
            || endsAt <= startsAt || string.IsNullOrWhiteSpace(request.TimeZoneId)
            || !TimeZoneInfo.TryFindSystemTimeZoneById(request.TimeZoneId, out var timeZone))
        {
            return null;
        }

        return new(request.Title, startsAt, endsAt, timeZone, request.Description, request.Location);
    }

    private static IResult InvalidRequest() => Results.Problem(
        "Provide a title, a recognized time zone ID, and an end time strictly after the start time.",
        statusCode: 400);

    private sealed record ValidatedRequest(
        string Title, DateTimeOffset StartsAt, DateTimeOffset EndsAt, TimeZoneInfo TimeZone,
        string? Description, string? Location);
}
