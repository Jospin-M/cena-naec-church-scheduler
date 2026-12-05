namespace ChurchScheduler.Domain;

/// <summary>Creates an assignment slot with a pending response and an optional assignee.</summary>
public sealed class ManualAssignment(string id, string teamId, string eventId, string positionId, string? memberId)
{
    public string Id { get; } = id;
    public string TeamId { get; } = teamId;
    public string EventId { get; } = eventId;
    public string PositionId { get; } = positionId;
    public string? MemberId { get; private set; } = memberId;
    public string Response { get; private set; } = "PENDING";

    /// <summary>Changes the assignee and resets the response to pending when the assignee changes.</summary>
    public void Reassign(string? memberId)
    {
        if (MemberId != memberId)
        {
            MemberId = memberId;
            Response = "PENDING";
        }
    }

    /// <summary>Records a confirmed or declined response from the current assignee and returns whether it was accepted.</summary>
    public bool TryRespond(string memberId, string response)
    {
        if (MemberId != memberId || response is not ("CONFIRMED" or "DECLINED"))
        {
            return false;
        }

        Response = response;
        return true;
    }
}
