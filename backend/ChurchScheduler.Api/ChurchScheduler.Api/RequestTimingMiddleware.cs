using System.Diagnostics;

namespace ChurchScheduler.Api;

internal sealed class RequestTimingMiddleware(RequestDelegate next, ILogger<RequestTimingMiddleware> logger)
{
    public Task InvokeAsync(HttpContext context)
    {
        var started = Stopwatch.GetTimestamp();
        context.Response.OnCompleted(() =>
        {
            logger.LogInformation(
                "HTTP {Method} completed with status {StatusCode} in {ElapsedMilliseconds:F2} ms ({TraceId})",
                context.Request.Method, context.Response.StatusCode,
                Stopwatch.GetElapsedTime(started).TotalMilliseconds, context.TraceIdentifier);
            return Task.CompletedTask;
        });

        return next(context);
    }
}
