using ChurchScheduler.Application;
using ChurchScheduler.Domain;

namespace ChurchScheduler.Api;

internal static class EventEndpoints
{
    /// <summary>Validates an event request and returns the new event with its resource URL.</summary>
    internal static async Task<IResult> CreateAsync(
        string teamId, EventWriteRequest? request, CreateEvent createEvent, TimeProvider clock,
        CancellationToken cancellationToken)
    {
        if (ReadRequest(request) is not { } input)
        {
            return InvalidRequest();
        }

        if (PracticeEventType.Matches(input.Title) || ThursdayEventType.Matches(input.Title))
        {
            return RestrictedTypeRequiresEditor();
        }

        if (!EventSchedule.IsAllowed(input.StartsAt, input.EndsAt, input.TimeZone, clock.GetUtcNow()))
        {
            return PastDate();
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

    /// <summary>Returns a single event scoped to the requested team.</summary>
    internal static async Task<IResult> GetAsync(
        string teamId, string eventId, GetEvent getEvent, CancellationToken cancellationToken)
    {
        var scheduledEvent = await getEvent.ExecuteAsync(teamId, eventId, cancellationToken);
        return scheduledEvent is null ? Results.NotFound() : Results.Ok(EventResponse.From(scheduledEvent));
    }

    /// <summary>Returns the team's ordered event list, optionally limited to upcoming events.</summary>
    internal static async Task<IResult> ListAsync(
        string teamId, bool? upcoming, ListTeamEvents listEvents, CancellationToken cancellationToken)
    {
        var events = await listEvents.ExecuteAsync(teamId, upcoming == true, cancellationToken);
        return events is null ? Results.NotFound() : Results.Ok(events.Select(EventResponse.From).ToArray());
    }

    /// <summary>Validates and replaces the event's editable fields.</summary>
    internal static async Task<IResult> UpdateAsync(
        string teamId, string eventId, EventWriteRequest? request, UpdateEvent updateEvent,
        CancellationToken cancellationToken)
    {
        if (ReadRequest(request) is not { } input)
        {
            return InvalidRequest();
        }

        if (PracticeEventType.Matches(input.Title) || ThursdayEventType.Matches(input.Title))
        {
            return RestrictedTypeRequiresEditor();
        }

        var result = await updateEvent.ExecuteAsync(
            teamId, eventId, input.Title, input.StartsAt, input.EndsAt, input.TimeZone,
            input.Description, input.Location, cancellationToken);
        if (result.DateInPast)
        {
            return PastDate();
        }
        if (result.Conflict)
        {
            return Results.Problem("The event was cancelled or changed during the update.", statusCode: 409);
        }

        return result.Event is null ? Results.NotFound() : Results.Ok(EventResponse.From(result.Event));
    }

    /// <summary>Requests publication of a draft event.</summary>
    internal static Task<IResult> PublishAsync(
        string teamId, string eventId, ChangeEventStatus change, CancellationToken cancellationToken) =>
        TransitionAsync(teamId, eventId, Event.EventStatus.PUBLISHED, change, cancellationToken);

    /// <summary>Returns a published event to draft without removing its assignments.</summary>
    internal static Task<IResult> UnpublishAsync(
        string teamId, string eventId, ChangeEventStatus change, CancellationToken cancellationToken) =>
        TransitionAsync(teamId, eventId, Event.EventStatus.DRAFT, change, cancellationToken);

    /// <summary>Cancels a draft or published event while retaining its scheduling records.</summary>
    internal static Task<IResult> CancelAsync(
        string teamId, string eventId, ChangeEventStatus change, CancellationToken cancellationToken) =>
        TransitionAsync(teamId, eventId, Event.EventStatus.CANCELLED, change, cancellationToken);

    /// <summary>Deletes an active upcoming event and its assignment and availability records.</summary>
    internal static async Task<IResult> DeleteAsync(
        string teamId, string eventId, IEventRepository events, TimeProvider clock, CancellationToken cancellationToken) =>
        TeamSchedulingEndpoints.Write(
            await events.DeleteUpcomingAsync(teamId, eventId, clock.GetUtcNow(), cancellationToken), Results.NoContent());

    /// <summary>Maps the application transition result to the corresponding HTTP response.</summary>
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

    /// <summary>Creates a draft and its assignment selections as one operation.</summary>
    internal static Task<IResult> CreateFromEditorAsync(
        string teamId, EditorRequest request, IEventEditor editor, TimeProvider clock,
        CancellationToken ct) =>
        SaveEditorAsync(teamId, null, request, request.EditorUserId, editor, clock, ct);

    /// <summary>Replaces event details and assignment selections as one operation.</summary>
    internal static Task<IResult> UpdateFromEditorAsync(
        string teamId, string eventId, EditorRequest request, IEventEditor editor, TimeProvider clock,
        CancellationToken ct) =>
        SaveEditorAsync(teamId, eventId, request, request.EditorUserId, editor, clock, ct);

    /// <summary>Validates the editor payload and translates the transactional write outcome to HTTP.</summary>
    internal static async Task<IResult> SaveEditorAsync(
        string teamId, string? eventId, EditorRequest request, string? editorUserId, IEventEditor editor, TimeProvider clock,
        CancellationToken ct)
    {
        var selections = request.Selections ?? [];
        if (ReadRequest(request.Event) is not { } input
            || editorUserId is not null && !TeamSchedulingEndpoints.ValidId(editorUserId)
            || selections.Any(item => item is null || !TeamSchedulingEndpoints.ValidId(item.PositionId)
                || item.UserId is not null && !TeamSchedulingEndpoints.ValidId(item.UserId))
            || selections.Where(item => item.SlotId is not null).GroupBy(item => item.SlotId).Any(group => group.Count() > 1))
        {
            return InvalidRequest();
        }

        Event? expected = null;
        var status = Event.EventStatus.DRAFT;
        if (eventId is not null)
        {
            if (ReadRequest(request.Expected) is not { } baseline
                || !Enum.TryParse(request.ExpectedStatus, out status) || status.ToString() != request.ExpectedStatus)
            {
                return Results.BadRequest();
            }

            expected = FromEditorFields(eventId, teamId, status, baseline);
        }

        if (!EventSchedule.IsAllowed(input.StartsAt, input.EndsAt, input.TimeZone, clock.GetUtcNow(), expected))
        {
            return PastDate();
        }

        var replacement = FromEditorFields(eventId ?? Guid.NewGuid().ToString("N"), teamId, status, input);
        var (result, saved) = await editor.SaveAsync(expected, replacement, selections, editorUserId, ct);
        return result == SchedulingResult.Saved && saved is not null
            ? eventId is null
                ? Results.Created($"/teams/{Uri.EscapeDataString(teamId)}/events/{saved.Id}", EventResponse.From(saved))
                : Results.Ok(EventResponse.From(saved))
            : TeamSchedulingEndpoints.Write(result, Results.Conflict());
    }

    /// <summary>Builds a domain snapshot from validated editor fields.</summary>
    private static Event FromEditorFields(string id, string teamId, Event.EventStatus status, ValidatedRequest input) =>
        new(id, teamId, input.Title, input.StartsAt, input.EndsAt, input.TimeZone, status, input.Description, input.Location);

    internal sealed record EditorRequest(
        EventWriteRequest? Event, EventWriteRequest? Expected, string? ExpectedStatus, EditorAssignment[]? Selections,
        string? EditorUserId);

    /// <summary>Rejects reserved types on write routes that do not accept an acting member.</summary>
    private static IResult RestrictedTypeRequiresEditor() => Results.Problem(
        "Use the event editor endpoint with an eligible team leader identity for this event type.",
        statusCode: StatusCodes.Status403Forbidden);

    /// <summary>Validates the event payload and resolves its time-zone identifier.</summary>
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

    /// <summary>Creates the problem response for an invalid event payload.</summary>
    private static IResult InvalidRequest() => Results.Problem(
        "Provide a title, a recognized time zone ID, and an end time strictly after the start time.",
        statusCode: 400);

    /// <summary>Rejects a new or changed schedule on a date before today in the event time zone.</summary>
    private static IResult PastDate() => Results.Problem(
        "Choose a date of today or later in the event time zone.", statusCode: 400);

    private sealed record ValidatedRequest(
        string Title, DateTimeOffset StartsAt, DateTimeOffset EndsAt, TimeZoneInfo TimeZone,
        string? Description, string? Location);
}
