using System.Net.Http.Json;
using System.Text.Json;

namespace ChurchScheduler.Api;

/// <summary>Translates development event address lookups to Google Places API requests.</summary>
internal sealed class GooglePlacesAddresses(HttpClient client, IConfiguration configuration,
    ILogger<GooglePlacesAddresses> logger)
{
    internal sealed record Search(string? Input, string? SessionToken);
    internal sealed record Selection(string? PlaceId, string? SessionToken);
    internal sealed record Suggestion(string PlaceId, string Label);
    private sealed record PredictionText(string? Text);
    private sealed record Prediction(string? PlaceId, PredictionText? Text);
    private sealed record PredictionRow(Prediction? PlacePrediction);
    private sealed record Predictions(PredictionRow[]? Suggestions);
    private sealed record Address(string? FormattedAddress);

    internal static async Task<IResult> SuggestAsync(
        Search search, GooglePlacesAddresses places, CancellationToken cancellationToken)
    {
        var input = search.Input?.Trim();
        if (input is null || input.Length is < 7 or > 256 || !Guid.TryParseExact(search.SessionToken, "D", out _))
        {
            return Results.BadRequest();
        }

        using var request = new HttpRequestMessage(HttpMethod.Post, "./places:autocomplete");
        request.Content = JsonContent.Create(new
        {
            input,
            search.SessionToken,
            includedPrimaryTypes = new[] { "street_address", "premise", "subpremise" }
        });
        var response = await places.ReadAsync<Predictions>(request,
            "suggestions.placePrediction.placeId,suggestions.placePrediction.text.text", cancellationToken);
        if (response is null) return Results.StatusCode(StatusCodes.Status503ServiceUnavailable);

        var suggestions = (response.Suggestions ?? [])
            .Select(row => row.PlacePrediction)
            .OfType<Prediction>()
            .Where(item => !string.IsNullOrWhiteSpace(item.PlaceId) && !string.IsNullOrWhiteSpace(item.Text?.Text))
            .DistinctBy(item => item.PlaceId)
            .Take(5)
            .Select(item => new Suggestion(item.PlaceId!, item.Text!.Text!))
            .ToArray();
        return Results.Ok(suggestions);
    }

    internal static async Task<IResult> ResolveAsync(
        Selection selection, GooglePlacesAddresses places, CancellationToken cancellationToken)
    {
        var placeId = selection.PlaceId;
        if (placeId is null || placeId.Length is < 1 or > 512
            || placeId.Any(character => !char.IsAsciiLetterOrDigit(character) && character is not ('_' or '-'))
            || !Guid.TryParseExact(selection.SessionToken, "D", out _))
        {
            return Results.BadRequest();
        }

        using var request = new HttpRequestMessage(HttpMethod.Get,
            $"places/{placeId}?sessionToken={selection.SessionToken}");
        var address = await places.ReadAsync<Address>(request, "formattedAddress", cancellationToken);
        return string.IsNullOrWhiteSpace(address?.FormattedAddress)
            ? Results.StatusCode(StatusCodes.Status503ServiceUnavailable)
            : Results.Ok(address);
    }

    private async Task<T?> ReadAsync<T>(
        HttpRequestMessage request, string fields, CancellationToken cancellationToken) where T : class
    {
        var key = configuration["GooglePlaces:ApiKey"]?.Trim();
        if (string.IsNullOrEmpty(key) || key == "YOUR_GOOGLE_PLACES_API_KEY")
        {
            logger.LogWarning("Address lookup requires a GooglePlaces:ApiKey setting on the scheduling API.");
            return null;
        }

        request.Headers.Add("X-Goog-Api-Key", key);
        request.Headers.Add("X-Goog-FieldMask", fields);
        try
        {
            using var response = await client.SendAsync(request, cancellationToken);
            if (!response.IsSuccessStatusCode)
            {
                logger.LogWarning("Google Places returned HTTP {StatusCode} for address lookup.",
                    (int)response.StatusCode);
                return null;
            }
            return await response.Content.ReadFromJsonAsync<T>(cancellationToken);
        }
        catch (Exception error) when (error is HttpRequestException or JsonException
            || error is OperationCanceledException && !cancellationToken.IsCancellationRequested)
        {
            logger.LogWarning("Google Places lookup failed with {ErrorType}.", error.GetType().Name);
            return null;
        }
    }
}
