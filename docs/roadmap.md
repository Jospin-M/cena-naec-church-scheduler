# Development roadmap

This roadmap tracks evidence in the current development branch against the project's development phases. A phase is complete when its product milestone is demonstrated in the repository.

| Status | Phase | Scope and evidence |
| --- | --- | --- |
| Learning milestones | 0–1 · Kotlin and Compose foundations | The mobile implementation reflects these foundations. The separate learning exercises are outside this repository. |
| Completed foundations | 2 · Kotlin Multiplatform client | Shared models, demo repositories, state holders, role-aware navigation, and core leader and member screens run with fictional data. Android and iOS hosts have CI build paths. |
| Completed foundations | 3 · ASP.NET Core API | The backend establishes Domain, Application, Infrastructure, and API boundaries, with tested team and event operations. Persistence now builds on that foundation. |
| Complete on SQL Server | 4 · Persistence and scheduling | SQL Server migrations, development seeding, and the [schema diagram](scheduling-schema.md) support the local workflow, including event cancellation, availability, assignments, and responses. Integration tests exercise persistence across restarts and transaction rollback. The original plan specified PostgreSQL. |
| Complete | 5 · Identity and authorization | The secured backend validates Entra access tokens and uses SQL Server for local identities, team and organization permissions, and invitation redemption. The [permission matrix](phase-5-permissions.md) defines access. The [live Entra smoke test](phase-5-smoke-test.md) passed with two test accounts. |
| Implemented, awaiting live mobile verification | 6 · Client–server integration | The secured client supports pre-assignment availability, member assignment responses, and Room-backed reads during an outage. The [Phase 6 smoke test](phase-6-smoke-test.md) defines the remaining live Android and iOS acceptance run. |
| Planned | 7–8 · Deployment and cloud security | Containerize the backend, deploy to Azure, and configure managed identity, secret storage, and least-privilege access. |
| Planned | 9–11 · Publication, notifications, and diagnostics | Add durable, asynchronous publication, push notifications, and production observability. Local publication currently updates scheduling state and member visibility. |
| Planned | 12–13 · Hardening and release | Verify reliability for a controlled pilot and make deployments reproducible through infrastructure as code and a documented release process. |

Calendar synchronization is deferred beyond V1. Settings screens can be exercised independently of production delivery services.
