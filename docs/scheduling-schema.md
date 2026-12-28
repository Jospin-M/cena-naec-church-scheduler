# Scheduling schema

The local scheduling API uses EF Core and SQL Server. The initial scheduling migration creates teams, roster entries, positions, events, availability, and assignments. The identity and invitation migrations add the organization, Entra user links, and onboarding records.

```mermaid
erDiagram
    organizations o|..o{ teams : owns
    organizations ||--o{ organization_admins : grants
    scheduling_users ||--o{ organization_admins : holds
    teams ||--o{ team_members : has
    teams ||--o{ team_positions : defines
    teams ||..o{ events : schedules
    team_members ||--o| team_users : links
    scheduling_users ||..o{ team_users : joins
    events ||--o{ event_availability : collects
    team_members ||--o{ event_availability : declares
    events ||..o{ assignments : has
    team_positions ||..o{ assignments : fills
    team_members o|..o{ assignments : receives
    organizations ||..o{ team_invitations : scopes
    team_members ||..o{ team_invitations : targets

    organizations {
        uuid Id PK
    }
    scheduling_users {
        uuid Id PK
        uuid TenantId UK "with ObjectId"
        uuid ObjectId UK "with TenantId"
    }
    organization_admins {
        uuid OrganizationId PK, FK
        uuid UserId PK, FK
    }
    teams {
        string Id PK
        uuid OrganizationId FK "nullable for local development"
    }
    team_members {
        string TeamId PK, FK
        string MemberId PK
        string Role
    }
    team_users {
        string TeamId PK, FK
        string MemberId PK, FK
        uuid UserId FK
    }
    team_positions {
        string TeamId PK, FK
        string Id PK
        string Name
    }
    events {
        string Id PK
        string TeamId FK
        string Status
        rowversion Version
    }
    event_availability {
        string TeamId PK, FK
        string EventId PK, FK
        string MemberId PK, FK
        string Status
    }
    assignments {
        string Id PK
        string TeamId FK
        string EventId FK
        string PositionId FK
        string MemberId FK "nullable for an open slot"
        string Response
    }
    team_invitations {
        uuid Id PK
        uuid OrganizationId FK
        string TeamId FK
        string MemberId FK
        string TokenDigest UK
        string Role
        datetimeoffset ExpiresAt
        datetimeoffset ConsumedAt "nullable"
        datetimeoffset RevokedAt "nullable"
    }
```

Availability has one row per team, event, and member. Composite foreign keys use the event's alternate key `(TeamId, Id)` and the roster's primary key `(TeamId, MemberId)` to keep the records on the same team. Assignments use those references and a team-scoped position reference. Unfilled slots have no member and a pending response.

The Entra tenant and object ID pair identifies one application user. The roster link also enforces one roster entry per user per team. Invitation redemption checks the subject, organization, role, and expiry before consuming the invitation and creating that link in one transaction.

Event edits use the SQL Server row version or the editor's original snapshot to detect concurrent changes. Assignments, availability, and the transactional editor lock the event before changing dependent records. Cancellation preserves these records and closes the event to further writes.
