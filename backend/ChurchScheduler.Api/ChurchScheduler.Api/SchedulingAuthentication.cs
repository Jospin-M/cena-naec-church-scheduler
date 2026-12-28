using System.Security.Claims;
using ChurchScheduler.Application;
using Microsoft.AspNetCore.Authentication.JwtBearer;
using Microsoft.AspNetCore.Authorization;
using Microsoft.Identity.Web;

namespace ChurchScheduler.Api;

internal static class SchedulingAuthentication
{
    internal const string SignedIn = "SchedulingUser";

    internal static void AddSchedulingAuthentication(this WebApplicationBuilder builder)
    {
        var settings = builder.Configuration.GetSection("AzureAd");
        if (!Guid.TryParse(settings["TenantId"], out var tenantId)
            || !Guid.TryParse(settings["ClientId"], out _)
            || !Uri.TryCreate(settings["Instance"], UriKind.Absolute, out var instance)
            || instance.Scheme != Uri.UriSchemeHttps
            || string.IsNullOrWhiteSpace(settings["Scope"]))
        {
            throw new InvalidOperationException("Configure AzureAd Instance, TenantId, ClientId, and Scope.");
        }
        var scope = settings["Scope"]!;

        builder.Services.AddAuthentication(JwtBearerDefaults.AuthenticationScheme)
            .AddMicrosoftIdentityWebApi(settings);
        builder.Services.Configure<JwtBearerOptions>(JwtBearerDefaults.AuthenticationScheme, options =>
        {
            options.MapInboundClaims = false;
            options.IncludeErrorDetails = false;
        });
        builder.Services.AddAuthorizationBuilder().AddPolicy(SignedIn, policy => policy
            .RequireAuthenticatedUser()
            .RequireAssertion(context =>
                ReadIdentity(context.User) is { } identity && identity.TenantId == tenantId
                && context.User.FindAll("scp").Any(claim =>
                    claim.Value.Split(' ', StringSplitOptions.RemoveEmptyEntries).Contains(scope, StringComparer.Ordinal))));
        builder.Services.AddSingleton<IAuthorizationHandler, ManageTeamEventsHandler>();
    }

    internal static ExternalUser? ReadIdentity(ClaimsPrincipal principal) =>
        Guid.TryParse(principal.FindFirstValue("tid"), out var tenantId)
        && Guid.TryParse(principal.FindFirstValue("oid"), out var objectId)
            ? new(tenantId, objectId)
            : null;
}

internal sealed class ManageTeamEvents : IAuthorizationRequirement
{
    internal static readonly ManageTeamEvents Requirement = new();
}

internal sealed class ManageTeamEventsHandler : AuthorizationHandler<ManageTeamEvents, TeamAccess>
{
    protected override Task HandleRequirementAsync(
        AuthorizationHandlerContext context, ManageTeamEvents requirement, TeamAccess resource)
    {
        if (resource.CanManageEvents)
        {
            context.Succeed(requirement);
        }
        return Task.CompletedTask;
    }
}
