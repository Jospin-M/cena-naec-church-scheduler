using System.Xml.Linq;

namespace ChurchScheduler.Domain
{
    public class Event
    {
        public enum EventStatus
        {
            DRAFT,
            PUBLISHED
        }

        public string Id { get; }
        public string TeamId { get; }
        public string Title { get; private set; }
        public DateTimeOffset StartsAt { get; private set; }
        public DateTimeOffset EndsAt { get; private set; }
        public TimeZoneInfo TimeZoneId { get; private set; }
        public EventStatus Status { get; private set; }
        public string? Description { get; set; }
        public string? Location { get; set; }
    
        public Event(string id, string teamId, string title, DateTimeOffset startsAt, DateTimeOffset endsAt, TimeZoneInfo timeZoneId, EventStatus status, string? description, string? location)
        {
            if(string.IsNullOrWhiteSpace(id))
            {
                throw new ArgumentException("Id cannot be empty.");
            }
            else if(string.IsNullOrWhiteSpace(teamId))
            {
                throw new ArgumentException("Team Id cannot be empty.");
            }
            else if(string.IsNullOrEmpty(title))
            {
                throw new ArgumentException("Title cannot be empty");
            }

            Id = id;
            TeamId = teamId;
            Title = title;
            StartsAt = startsAt;
            EndsAt = endsAt;
            TimeZoneId = timeZoneId;
            Status = status;
            Description = description;
            Location = location;
        }
    }
}
