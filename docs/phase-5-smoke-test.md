# Phase 5 live Entra smoke test

The local HTTPS API accepted delegated access tokens issued by Microsoft Entra External ID for two distinct test accounts. The run used the existing `cena_token_smoke` SQL Server database and fictional Worship and Welcome teams. The member account received a temporary organization administrator grant for the organization-scope checks.

| Check | Observed result |
| --- | --- |
| Authenticate and link users | An anonymous request returned `401`. Each account returned `200` from `GET /me` and resolved to a distinct local user. |
| Enforce team leader scope | The Worship leader created a draft (`201`) and edited it (`200`). The same token was denied when editing a Welcome event (`403`). |
| Enforce organization scope | With the temporary grant, the account edited a Worship event (`200`) and was denied on Welcome in a different organization (`403`). |
| Enforce invitation lifecycle | The intended account redeemed its invitation (`204`). The API rejected reuse and rejected revoked and expired invitations (`409`). Redemption by a different Entra account returned `404`. |
| Enforce member permissions | The member's schedule contained only Worship assignments (`200`). The member confirmed their own assignment (`204`). Editing was forbidden (`403`), the draft was hidden (`404`), and responding for another assignee was rejected (`409`). |

SQL Server confirmed one linked leader, one linked member, one redeemed invitation, and the saved assignment confirmation. The temporary administrator grant was removed after testing. The API and harness logs contained no access-token or invitation-secret values.
