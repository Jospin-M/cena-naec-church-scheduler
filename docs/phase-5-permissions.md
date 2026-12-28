# Phase 5 permissions

The API applies permissions to the team, organization, or member record involved in each operation. A person can lead one team and be a member of another. An organization administrator has authority only within their organization.

| Operation | Member | Team leader | Organization administrator |
| --- | --- | --- | --- |
| View published events and roster | Own teams | Led teams | Teams in own organization |
| View drafts, cancelled events, team availability, and assignment responses | — | Led teams | Teams in own organization |
| Create, edit, publish, unpublish, cancel, or delete events | — | Led teams | Teams in own organization |
| Assign or reassign members and manage scheduling positions | — | Led teams | Teams in own organization |
| Set availability, view personal schedule, or respond to an assignment | Own records | Own records | Own records |
| Invite or manage members | — | Led teams, member role only | Teams in own organization |
| Grant or revoke team leadership and administer teams | — | — | Own organization |

An authenticated user without membership can redeem a valid invitation for their account. Membership grants apply only to the invitation's target team and role. Organization administration is provisioned separately.

The event editor's create and update routes share the same permission. The server resolves the team from persistence and obtains the acting roster identity from the authenticated user's team link. The existing eligibility rules for reserved event types still apply. Members use their own schedule and availability routes, and assignment responses apply only to the signed-in assignee.

Missing or invalid authentication receives HTTP 401. An authenticated caller without permission receives HTTP 403. An authorized team actor receives HTTP 404 for an event that does not exist in that team.
