using System.Text.Json.Serialization;


namespace ChurchScheduler.Api
{
    public record EventWriteRequest(
        string? Title,
        [property: JsonConverter(typeof(EventTimestampConverter))] DateTimeOffset? StartsAt,
        [property: JsonConverter(typeof(EventTimestampConverter))] DateTimeOffset? EndsAt,
        string? TimeZoneId,
        string? Description = null,
        string? Location = null
    );
}
