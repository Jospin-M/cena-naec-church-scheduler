using ChurchScheduler.Api;
using ChurchScheduler.Application;
using ChurchScheduler.Infrastructure;

var builder = WebApplication.CreateBuilder(args);

// Add services to the container.
// Learn more about configuring OpenAPI at https://aka.ms/aspnet/openapi
builder.Services.AddOpenApi();
builder.Services.AddSingleton<IEventRepository, InMemoryEventRepository>();
builder.Services.AddSingleton<ITeamRepository, InMemoryTeamRepository>();
builder.Services.AddSingleton(TimeProvider.System);
builder.Services.AddScoped<CreateEvent>();
builder.Services.AddScoped<GetEvent>();
builder.Services.AddScoped<ListTeamEvents>();
builder.Services.AddScoped<UpdateEvent>();
builder.Services.AddScoped<TeamOperations>();

var app = builder.Build();

// Configure the HTTP request pipeline.
if (app.Environment.IsDevelopment())
{
    app.MapOpenApi();
}

if (app.Configuration.GetValue<bool>("RequestTiming:Enabled"))
{
    app.UseMiddleware<RequestTimingMiddleware>();
}

app.UseHttpsRedirection();

app.MapPost("/teams", TeamEndpoints.CreateAsync);
app.MapGet("/teams", TeamEndpoints.ListAsync);
app.MapGet("/teams/{teamId}", TeamEndpoints.GetAsync);
app.MapPost("/teams/{teamId}/events", EventEndpoints.CreateAsync);
app.MapGet("/teams/{teamId}/events", EventEndpoints.ListAsync);
app.MapGet("/teams/{teamId}/events/{eventId}", EventEndpoints.GetAsync);
app.MapPut("/teams/{teamId}/events/{eventId}", EventEndpoints.UpdateAsync);

var summaries = new[]
{
    "Freezing", "Bracing", "Chilly", "Cool", "Mild", "Warm", "Balmy", "Hot", "Sweltering", "Scorching"
};

app.MapGet("/weatherforecast", () =>
{
    var forecast = Enumerable.Range(1, 5).Select(index =>
        new WeatherForecast
        (
            DateOnly.FromDateTime(DateTime.Now.AddDays(index)),
            Random.Shared.Next(-20, 55),
            summaries[Random.Shared.Next(summaries.Length)]
        ))
        .ToArray();
    return forecast;
})
.WithName("GetWeatherForecast");

app.Run();

internal record WeatherForecast(DateOnly Date, int TemperatureC, string? Summary)
{
    public int TemperatureF => 32 + (int)(TemperatureC / 0.5556);
}
