
namespace ChurchScheduler.Api
{
    public record EventWriteRequest(
        string? Title,
        DateTimeOffset? StartsAt,
        DateTimeOffset? EndsAt,
        string? TimeZoneId,
        string? Description = null,
        string? Location = null
    );
}
