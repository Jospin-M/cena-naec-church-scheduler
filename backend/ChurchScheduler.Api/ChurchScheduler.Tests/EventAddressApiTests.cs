using System.Net;
using System.Net.Http.Json;
using System.Text.Json;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.VisualStudio.TestTools.UnitTesting;

namespace ChurchScheduler.Tests;

[TestClass]
public sealed class EventAddressApiTests
{
    [TestMethod]
    public async Task LookupRequiresSevenTrimmedCharactersAndResolvesOneOfAtMostFivePredictions()
    {
        var provider = new PlacesHandler();
        await using var host = new WebApplicationFactory<Program>().WithWebHostBuilder(builder =>
        {
            builder.UseEnvironment("Development");
            builder.UseSetting("GooglePlaces:ApiKey", "test-key");
            builder.ConfigureServices(services => services.AddHttpClient("GooglePlacesAddresses")
                .ConfigurePrimaryHttpMessageHandler(() => provider));
        });
        using var client = host.CreateClient(new WebApplicationFactoryClientOptions
        {
            BaseAddress = new Uri("https://localhost")
        });
        var sessionToken = Guid.NewGuid().ToString();

        using var tooShort = await client.PostAsJsonAsync("/event-addresses/suggestions",
            new { input = " 123456 ", sessionToken });
        Assert.AreEqual(HttpStatusCode.BadRequest, tooShort.StatusCode);
        Assert.AreEqual(0, provider.Calls);

        using var predictions = await client.PostAsJsonAsync("/event-addresses/suggestions",
            new { input = " 123 Main ", sessionToken });
        predictions.EnsureSuccessStatusCode();
        var rows = await predictions.Content.ReadFromJsonAsync<JsonElement>();
        Assert.AreEqual(5, rows.GetArrayLength());
        Assert.AreEqual("123 Main", provider.SearchInput);
        Assert.AreEqual(sessionToken, provider.SearchToken);

        using var address = await client.PostAsJsonAsync("/event-addresses/resolve",
            new { placeId = rows[0].GetProperty("placeId").GetString(), sessionToken });
        address.EnsureSuccessStatusCode();
        var resolved = await address.Content.ReadFromJsonAsync<JsonElement>();
        Assert.AreEqual("123 Main Street", resolved.GetProperty("formattedAddress").GetString());
        Assert.AreEqual(2, provider.Calls);
        Assert.AreEqual($"/v1/places/place_0?sessionToken={sessionToken}", provider.DetailsPath);
    }

    [TestMethod]
    public async Task LookupWithNoConfiguredKeyReturnsUnavailableWithoutCallingGoogle()
    {
        var provider = new PlacesHandler();
        await using var host = new WebApplicationFactory<Program>().WithWebHostBuilder(builder =>
        {
            builder.UseEnvironment("Development");
            builder.UseSetting("GooglePlaces:ApiKey", " ");
            builder.ConfigureServices(services => services.AddHttpClient("GooglePlacesAddresses")
                .ConfigurePrimaryHttpMessageHandler(() => provider));
        });
        using var client = host.CreateClient(new WebApplicationFactoryClientOptions
        {
            BaseAddress = new Uri("https://localhost")
        });
        using var response = await client.PostAsJsonAsync("/event-addresses/suggestions",
            new { input = "123 Main", sessionToken = Guid.NewGuid().ToString() });
        Assert.AreEqual(HttpStatusCode.ServiceUnavailable, response.StatusCode);
        Assert.AreEqual(0, provider.Calls);
    }

    private sealed class PlacesHandler : HttpMessageHandler
    {
        internal int Calls { get; private set; }
        internal string? SearchInput { get; private set; }
        internal string? SearchToken { get; private set; }
        internal string? DetailsPath { get; private set; }

        protected override async Task<HttpResponseMessage> SendAsync(
            HttpRequestMessage request, CancellationToken cancellationToken)
        {
            Calls++;
            Assert.AreEqual("test-key", request.Headers.GetValues("X-Goog-Api-Key").Single());
            if (request.Method == HttpMethod.Post)
            {
                Assert.AreEqual("/v1/places:autocomplete", request.RequestUri?.AbsolutePath);
                var payload = await request.Content!.ReadFromJsonAsync<JsonElement>(cancellationToken);
                SearchInput = payload.GetProperty("input").GetString();
                SearchToken = payload.GetProperty("sessionToken").GetString();
                return new HttpResponseMessage(HttpStatusCode.OK)
                {
                    Content = JsonContent.Create(new
                    {
                        suggestions = Enumerable.Range(0, 6).Select(index => new
                        {
                            placePrediction = new { placeId = $"place_{index}", text = new { text = $"Address {index}" } }
                        })
                    })
                };
            }

            DetailsPath = request.RequestUri?.PathAndQuery;
            return new HttpResponseMessage(HttpStatusCode.OK)
            {
                Content = JsonContent.Create(new { formattedAddress = "123 Main Street" })
            };
        }
    }
}
