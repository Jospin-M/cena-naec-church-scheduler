namespace ChurchScheduler.Domain;

public sealed class ManualAssignment(string id, string teamId, string eventId, string positionId, string? memberId)
{
    public string Id { get; } = id;
    public string TeamId { get; } = teamId;
    public string EventId { get; } = eventId;
    public string PositionId { get; } = positionId;
    public string? MemberId { get; private set; } = memberId;
    public string Response { get; private set; } = "PENDING";

    public void Reassign(string? memberId)
    {
        if (MemberId != memberId)
        {
            MemberId = memberId;
            Response = "PENDING";
        }
    }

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
