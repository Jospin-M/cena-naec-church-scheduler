
namespace ChurchScheduler.Api
{
    public record CreateEventRequest(
        string? Title,
        DateTimeOffset? StartsAt,
        DateTimeOffset? EndsAt,
        string? TimeZoneId,
        string? Description = null,
        string? Location = null
    );
}
