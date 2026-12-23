using System.Net;
using System.Net.Http.Json;
using System.Security.Claims;
using System.Text.Encodings.Web;
using ChurchScheduler.Application;
using ChurchScheduler.Domain;
using Microsoft.AspNetCore.Authentication;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.AspNetCore.TestHost;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.DependencyInjection.Extensions;
using Microsoft.Extensions.Logging;
using Microsoft.Extensions.Options;
using Microsoft.VisualStudio.TestTools.UnitTesting;

namespace ChurchScheduler.Tests;

[TestClass]
public sealed class SecuredEventEditorApiTests
{
    private const string Tenant = "10000000-0000-0000-0000-000000000001";
    private const string Scope = "scheduling.access";
    private const string TestScheme = "Test";
    private static readonly Guid Leader = Guid.Parse("20000000-0000-0000-0000-000000000001");
    private static readonly Guid Member = Guid.Parse("20000000-0000-0000-0000-000000000002");
    private static readonly Guid Admin = Guid.Parse("20000000-0000-0000-0000-000000000003");

    [TestMethod]
    public async Task UpdateUsesTheSignedInLeadersRosterIdAndRejectsOtherTeams()
    {
        await using var host = CreateHost(out var editor);
        using var client = CreateClient(host);
        client.DefaultRequestHeaders.Add("Test-User", Leader.ToString());

        using var allowed = await client.PutAsJsonAsync("/teams/ushers/events/event-1/editor", EditorRequest());
        Assert.AreEqual(HttpStatusCode.OK, allowed.StatusCode);
        Assert.AreEqual(("ushers", "ushers-leader"), editor.Writes.Single());

        using var denied = await client.PutAsJsonAsync("/teams/choir/events/event-2/editor", EditorRequest());
        Assert.AreEqual(HttpStatusCode.Forbidden, denied.StatusCode);
        Assert.HasCount(1, editor.Writes);
    }

    [TestMethod]
    public async Task CreateRequiresAuthenticationScopeAndTeamPermission()
    {
        await using var host = CreateHost(out var editor);
        using var client = CreateClient(host);
        const string route = "/teams/ushers/events/editor";

        using var anonymous = await client.PostAsJsonAsync(route, EditorRequest());
        Assert.AreEqual(HttpStatusCode.Unauthorized, anonymous.StatusCode);

        client.DefaultRequestHeaders.Add("Test-User", Member.ToString());
        using var member = await client.PostAsJsonAsync(route, EditorRequest());
        Assert.AreEqual(HttpStatusCode.Forbidden, member.StatusCode);

        client.DefaultRequestHeaders.Remove("Test-User");
        client.DefaultRequestHeaders.Add("Test-User", Leader.ToString());
        client.DefaultRequestHeaders.Add("Test-Scope", "unrelated.scope");
        using var wrongScope = await client.PostAsJsonAsync(route, EditorRequest());
        Assert.AreEqual(HttpStatusCode.Forbidden, wrongScope.StatusCode);
        Assert.IsEmpty(editor.Writes);

        client.DefaultRequestHeaders.Remove("Test-Scope");
        using var allowed = await client.PostAsJsonAsync(route, EditorRequest());
        Assert.AreEqual(HttpStatusCode.Created, allowed.StatusCode);
        Assert.AreEqual(("ushers", "ushers-leader"), editor.Writes.Single());
    }

    [TestMethod]
    public async Task AdminCanEditOnlyWithinTheOrganization()
    {
        await using var host = CreateHost(out var editor);
        using var client = CreateClient(host);
        client.DefaultRequestHeaders.Add("Test-User", Admin.ToString());

        using var allowed = await client.PutAsJsonAsync("/teams/ushers/events/event-1/editor", EditorRequest());
        Assert.AreEqual(HttpStatusCode.OK, allowed.StatusCode);
        Assert.AreEqual(("ushers", (string?)null), editor.Writes.Single());

        using var denied = await client.PutAsJsonAsync("/teams/choir/events/event-2/editor", EditorRequest());
        Assert.AreEqual(HttpStatusCode.Forbidden, denied.StatusCode);
        Assert.HasCount(1, editor.Writes);
    }

    private static WebApplicationFactory<Program> CreateHost(out RecordingEditor editor)
    {
        var writer = editor = new RecordingEditor();
        return new WebApplicationFactory<Program>().WithWebHostBuilder(builder =>
        {
            builder.UseSetting("AzureAd:Instance", "https://example.ciamlogin.com/");
            builder.UseSetting("AzureAd:TenantId", Tenant);
            builder.UseSetting("AzureAd:ClientId", "10000000-0000-0000-0000-000000000002");
            builder.UseSetting("AzureAd:Scope", Scope);
            builder.ConfigureTestServices(services =>
            {
                services.AddAuthentication(options =>
                {
                    options.DefaultAuthenticateScheme = TestScheme;
                    options.DefaultChallengeScheme = TestScheme;
                    options.DefaultForbidScheme = TestScheme;
                }).AddScheme<AuthenticationSchemeOptions, TestAuthentication>(TestScheme, _ => { });
                services.RemoveAll<ISchedulingIdentity>();
                services.AddSingleton<ISchedulingIdentity, TestIdentity>();
                services.RemoveAll<IEventEditor>();
                services.AddSingleton<IEventEditor>(writer);
            });
        });
    }

    private static HttpClient CreateClient(WebApplicationFactory<Program> host) =>
        host.CreateClient(new WebApplicationFactoryClientOptions { BaseAddress = new Uri("https://localhost") });

    private static object EditorRequest()
    {
        var startsAt = DateTimeOffset.UtcNow.AddDays(7);
        var fields = new { Title = "Service", StartsAt = startsAt, EndsAt = startsAt.AddHours(1), TimeZoneId = "UTC" };
        return new { Event = fields, Expected = fields, ExpectedStatus = "DRAFT", EditorUserId = "caller-supplied" };
    }

    private sealed class TestAuthentication(
        IOptionsMonitor<AuthenticationSchemeOptions> options, ILoggerFactory logger, UrlEncoder encoder)
        : AuthenticationHandler<AuthenticationSchemeOptions>(options, logger, encoder)
    {
        protected override Task<AuthenticateResult> HandleAuthenticateAsync()
        {
            if (!Request.Headers.TryGetValue("Test-User", out var user))
            {
                return Task.FromResult(AuthenticateResult.NoResult());
            }
            var scope = Request.Headers.TryGetValue("Test-Scope", out var requestedScope)
                ? requestedScope.ToString()
                : Scope;
            Claim[] claims = [new("tid", Tenant), new("oid", user.ToString()), new("scp", scope)];
            var principal = new ClaimsPrincipal(new ClaimsIdentity(claims, Scheme.Name));
            return Task.FromResult(AuthenticateResult.Success(new AuthenticationTicket(principal, Scheme.Name)));
        }
    }

    private sealed class TestIdentity : ISchedulingIdentity
    {
        public Task<Guid> GetOrCreateUserAsync(ExternalUser identity, CancellationToken ct) =>
            Task.FromResult(identity.ObjectId);

        public Task<TeamAccess?> GetTeamAccessAsync(string teamId, Guid userId, CancellationToken ct) =>
            Task.FromResult<TeamAccess?>(teamId == "ushers"
                ? new(teamId, userId == Leader ? "ushers-leader" : userId == Member ? "ushers-member" : null,
                    userId == Leader, userId == Admin)
                : new(teamId, null, false, false));
    }

    private sealed class RecordingEditor : IEventEditor
    {
        internal List<(string TeamId, string? MemberId)> Writes { get; } = [];

        public Task<(SchedulingResult Result, Event? Event)> SaveAsync(
            Event? expected, Event replacement, IReadOnlyList<EditorAssignment> selections, string? editorUserId,
            CancellationToken ct)
        {
            Writes.Add((replacement.TeamId, editorUserId));
            return Task.FromResult<(SchedulingResult, Event?)>((SchedulingResult.Saved, replacement));
        }
    }
}
