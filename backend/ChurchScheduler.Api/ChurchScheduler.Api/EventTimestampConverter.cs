using System.Text.Json;
using System.Text.Json.Serialization;

namespace ChurchScheduler.Api;

internal sealed class EventTimestampConverter : JsonConverter<DateTimeOffset?>
{
    public override DateTimeOffset? Read(ref Utf8JsonReader reader, Type typeToConvert, JsonSerializerOptions options)
    {
        if (reader.TokenType == JsonTokenType.Null)
        {
            return null;
        }

        if (reader.TokenType == JsonTokenType.String
            && reader.GetString() is { } text
            && (text.EndsWith('Z') || (text.Length >= 6 && text[^6] is '+' or '-' && text[^3] == ':'))
            && reader.TryGetDateTimeOffset(out var timestamp))
        {
            return timestamp;
        }

        throw new JsonException("An event timestamp must include an explicit UTC offset or Z.");
    }

    public override void Write(Utf8JsonWriter writer, DateTimeOffset? value, JsonSerializerOptions options)
    {
        if (value is { } timestamp)
        {
            writer.WriteStringValue(timestamp);
        }
        else
        {
            writer.WriteNullValue();
        }
    }
}
