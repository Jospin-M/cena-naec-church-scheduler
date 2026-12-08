namespace ChurchScheduler.Domain
{
    public class Event
    {
        public enum EventStatus
        {
            DRAFT,
            PUBLISHED,
            CANCELLED
        }

        public string Id { get; }
        public string TeamId { get; }
        public string Title { get; private set; }
        public DateTimeOffset StartsAt { get; private set; }
        public DateTimeOffset EndsAt { get; private set; }
        public TimeZoneInfo TimeZone { get; private set; }
        public EventStatus Status { get; private set; }
        public string? Description { get; set; }
        public string? Location { get; private set; }

        /// <summary>Returns a replacement event for an allowed lifecycle transition, or null for an invalid transition.</summary>
        public Event? TransitionTo(EventStatus status) => (Status, status) switch
        {
            (EventStatus.DRAFT, EventStatus.PUBLISHED or EventStatus.CANCELLED) or
            (EventStatus.PUBLISHED, EventStatus.DRAFT or EventStatus.CANCELLED) =>
                new Event(Id, TeamId, Title, StartsAt, EndsAt, TimeZone, status, Description, Location),
            _ => null
        };
    
        /// <summary>Creates an event and validates its identity, title, time zone, and duration.</summary>
        public Event(
            string id, 
            string teamId, 
            string title, 
            DateTimeOffset startsAt, 
            DateTimeOffset endsAt, 
            TimeZoneInfo timeZone, 
            EventStatus status, 
            string? description, 
            string? location
        )
        {
            if(string.IsNullOrWhiteSpace(id))
            {
                throw new ArgumentException("Id cannot be empty.");
            }
            else if(string.IsNullOrWhiteSpace(teamId))
            {
                throw new ArgumentException("Team Id cannot be empty.");
            }
            else if(string.IsNullOrWhiteSpace(title))
            {
                throw new ArgumentException("Title cannot be empty");
            }
            else if(DateTimeOffset.Compare(startsAt, endsAt) >= 0)
            {
                throw new ArgumentException("End time must be after start time");
            }
            else if(timeZone == null)
            {
                throw new ArgumentException("TimeZone cannt be null");
            }

            Id = id;
            TeamId = teamId;
            Title = title;
            StartsAt = startsAt;
            EndsAt = endsAt;
            TimeZone = timeZone;
            Status = status;
            Description = description;
            Location = location;
        }
    }
}
