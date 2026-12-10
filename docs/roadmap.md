# Development roadmap

This roadmap tracks evidence in the current development branch against the project's development phases. A phase is complete when its product milestone is demonstrated in the repository.

| Status | Phase | Scope and evidence |
| --- | --- | --- |
| Learning milestones | 0–1 · Kotlin and Compose foundations | The mobile implementation reflects these foundations. The separate learning exercises are outside this repository. |
| Completed foundations | 2 · Kotlin Multiplatform client | Shared models, demo repositories, state holders, role-aware navigation, and core leader and member screens run with fictional data. Android and iOS hosts have CI build paths. |
| Completed foundations | 3 · ASP.NET Core API | The backend establishes Domain, Application, Infrastructure, and API boundaries, with tested team and event operations. Persistence now builds on that foundation. |
| Current | 4 · Persistence and scheduling | SQL Server migrations and development seeding support the local scheduling workflow. The original plan specified PostgreSQL. SQL Server is the active provider, and the earlier PostgreSQL work remains available for reference. |
| Next | 5 · Identity and authorization | Add identity and onboarding, then enforce team-scoped permissions on the server. The current API uses caller-supplied development identities. |
| Partially implemented | 6 · Client–server integration | The client already connects to the local scheduling API, maps HTTP responses, and caches recent reads. The secured leader and member workflows depend on phase 5. |
| Planned | 7–8 · Deployment and cloud security | Containerize the backend, deploy to Azure, and configure managed identity, secret storage, and least-privilege access. |
| Planned | 9–11 · Publication, notifications, and diagnostics | Add durable, asynchronous publication, push notifications, and production observability. Local publication currently updates scheduling state and member visibility. |
| Planned | 12–13 · Hardening and release | Verify reliability for a controlled pilot and make deployments reproducible through infrastructure as code and a documented release process. |

Calendar synchronization is deferred beyond V1. Settings screens can be exercised independently of production delivery services.
