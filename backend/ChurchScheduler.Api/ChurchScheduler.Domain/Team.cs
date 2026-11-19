namespace ChurchScheduler.Domain
{
    public record Team
    {
        public string Id { get; }
        public string Name { get; private set; }
        public string? Description { get; set; }

        public Team(string Id, string Name, string? Description = null)
        {
            if(string.IsNullOrWhiteSpace(Id))
            {
                throw new ArgumentException("Id cannot be empty.");
            } 
            else if(string.IsNullOrWhiteSpace(Name)) 
            {
                throw new ArgumentException("Name cannot be empty.");
            }

            this.Id = Id;
            this.Name = Name;
            this.Description = Description;
        }

        public void Rename(string name)
        {
            if(!string.IsNullOrWhiteSpace(name))
            {
                this.Name = name;
            }
            else
            {
                throw new ArgumentException("Name cannot be empty.");
            }
        }
    }
}
