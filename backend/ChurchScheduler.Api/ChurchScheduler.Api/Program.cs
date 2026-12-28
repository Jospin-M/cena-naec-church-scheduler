using ChurchScheduler.Api;
using ChurchScheduler.Application;
using ChurchScheduler.Infrastructure;
using Microsoft.EntityFrameworkCore;

var builder = WebApplication.CreateBuilder(args);
var maintenance = args is ["--migrate"] or ["--seed"];
var secured = builder.Configuration.GetSection("AzureAd").Exists();
if (!maintenance && (secured || !builder.Environment.IsDevelopment()))
{
    builder.AddSchedulingAuthentication();
}

// Add services to the container.
// Learn more about configuring OpenAPI at https://aka.ms/aspnet/openapi
builder.Services.AddOpenApi();
builder.Services.AddHttpClient<GooglePlacesAddresses>(client =>
{
    client.BaseAddress = new Uri("https://places.googleapis.com/v1/");
    client.Timeout = TimeSpan.FromSeconds(5);
});
builder.Services.AddDbContext<SchedulingDbContext>((services, options) =>
{
    var configuration = services.GetRequiredService<IConfiguration>();
    var connection = configuration.GetConnectionString("Scheduling")
        ?? throw new InvalidOperationException("Set ConnectionStrings:Scheduling to use SQL Server.");
    options.UseSqlServer(connection);
});
builder.Services.AddScoped<IEventRepository, SqlServerEventRepository>();
builder.Services.AddScoped<ITeamRepository, SqlServerTeamRepository>();
builder.Services.AddScoped<ITeamScheduling, SqlServerTeamScheduling>();
builder.Services.AddScoped<IAssignmentScheduling, SqlServerAssignmentScheduling>();
builder.Services.AddScoped<ISchedulingQueries, SqlServerSchedulingQueries>();
builder.Services.AddScoped<IEventEditor, SqlServerEventEditor>();
builder.Services.AddScoped<ISchedulingIdentity, SqlServerSchedulingIdentity>();
builder.Services.AddScoped<ITeamInvitations, SqlServerTeamInvitations>();
builder.Services.AddSingleton(TimeProvider.System);
builder.Services.AddScoped<CreateEvent>();
builder.Services.AddScoped<GetEvent>();
builder.Services.AddScoped<ListTeamEvents>();
builder.Services.AddScoped<UpdateEvent>();
builder.Services.AddScoped<ChangeEventStatus>();
builder.Services.AddScoped<TeamOperations>();

var app = builder.Build();

if (maintenance)
{
    if (args[0] == "--seed" && !app.Environment.IsDevelopment())
    {
        throw new InvalidOperationException("Demo data is only available in Development.");
    }

    await using var scope = app.Services.CreateAsyncScope();
    var database = scope.ServiceProvider.GetRequiredService<SchedulingDbContext>();
    await database.Database.MigrateAsync();
    if (args[0] == "--seed")
    {
        await DevelopmentSchedulingSeed.ApplyAsync(database);
    }

    return;
}

// Configure the HTTP request pipeline.
if (app.Environment.IsDevelopment())
{
    app.MapOpenApi();
    if (!secured)
    {
        app.MapPost("/event-addresses/suggestions", GooglePlacesAddresses.SuggestAsync);
        app.MapPost("/event-addresses/resolve", GooglePlacesAddresses.ResolveAsync);
    }
}

if (app.Configuration.GetValue<bool>("RequestTiming:Enabled"))
{
    app.UseMiddleware<RequestTimingMiddleware>();
}

app.UseHttpsRedirection();

if (secured)
{
    app.Use(async (context, next) =>
    {
        if (!context.Request.IsHttps)
        {
            context.Response.StatusCode = StatusCodes.Status400BadRequest;
            return;
        }
        await next(context);
    });
    app.UseAuthentication();
    app.UseAuthorization();
    var api = app.MapGroup("").RequireAuthorization(SchedulingAuthentication.SignedIn);
    api.MapInvitations();
    api.MapSecuredScheduling(app.Environment.IsDevelopment());
    var teams = api.MapGroup("/teams/{teamId}");
    teams.MapPost("/events/editor", SecuredEventEditorEndpoints.CreateAsync);
    teams.MapPut("/events/{eventId}/editor", SecuredEventEditorEndpoints.UpdateAsync);
    app.Run();
    return;
}

app.MapPost("/teams", TeamEndpoints.CreateAsync);
app.MapGet("/teams", TeamEndpoints.ListAsync);
app.MapGet("/teams/{teamId}", TeamEndpoints.GetAsync);
app.MapPost("/teams/{teamId}/events", EventEndpoints.CreateAsync);
app.MapGet("/teams/{teamId}/events", EventEndpoints.ListAsync);
app.MapGet("/teams/{teamId}/events/{eventId}", EventEndpoints.GetAsync);
app.MapPut("/teams/{teamId}/events/{eventId}", EventEndpoints.UpdateAsync);
app.MapPost("/teams/{teamId}/events/{eventId}/publish", EventEndpoints.PublishAsync);
app.MapPost("/teams/{teamId}/events/{eventId}/unpublish", EventEndpoints.UnpublishAsync);
app.MapPost("/teams/{teamId}/events/{eventId}/cancel", EventEndpoints.CancelAsync);
app.MapDelete("/teams/{teamId}/events/{eventId}", EventEndpoints.DeleteAsync);
app.MapPost("/teams/{teamId}/events/editor", EventEndpoints.CreateFromEditorAsync);
app.MapPut("/teams/{teamId}/events/{eventId}/editor", EventEndpoints.UpdateFromEditorAsync);
app.MapTeamScheduling();
app.MapAssignments();

app.Run();

public partial class Program { }
