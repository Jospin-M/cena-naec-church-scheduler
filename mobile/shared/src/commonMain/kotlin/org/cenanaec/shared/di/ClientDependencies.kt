package org.cenanaec.shared.di

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlin.time.Instant
import org.cenanaec.shared.model.requireNonBlankIdentifier
import org.cenanaec.shared.platform.ClientEnvironment
import org.cenanaec.shared.platform.system.SystemClientEnvironment
import org.cenanaec.shared.repository.*
import org.cenanaec.shared.repository.local.DemoRepositoryData
import org.cenanaec.shared.repository.local.InMemoryRepositories
import org.cenanaec.shared.repository.local.LocalRepositoryData
import org.cenanaec.shared.repository.local.appDemoData
import org.cenanaec.shared.repository.remote.*
import org.cenanaec.shared.state.*

/**
 * Binds scheduling repositories to an authorized team using this account's existing connection.
 * The account session retains ownership of the network connection and closes it on sign-out.
 *
 * @param team Team selected from the signed-in account's authorized memberships.
 * @return A dependency graph scoped to that team.
 */
fun AuthenticatedScheduling.dependencies(team: SchedulingTeam): ClientDependencies =
    ClientDependencies.remote(http, activeTeam = team)

/**
 * Explicit composition root binding repository interfaces to one client session.
 *
 * Supply alternate implementations through this constructor, or use the local/demo
 * factories. Bindings are stable for the graph lifetime; state holders are always fresh
 * and own child jobs of caller-provided scopes. This graph owns no coroutine scope,
 * global registration, authentication session, or platform resources to dispose.
 *
 * @property users Profile binding shared by holders created from this graph.
 * @property teams Team and membership binding shared within this session.
 * @property events Event binding shared within this session.
 * @property availability Availability declaration binding shared within this session.
 * @property positions Scheduling-position binding shared within this session.
 * @property assignments Assignment and member-response binding shared within this session.
 * @property environment Injected wall-clock and current-zone boundary; defaults to the system adapter.
 * @property eventAddresses Optional autocomplete binding for the event editor.
 * @property securedTeam Server-authorized active team, present for a signed-in session.
 * @property refreshScheduling Invalidates current secured snapshots when returning to scheduling.
 * @property staleSchedulingSince Timestamp of the oldest local snapshot currently serving scheduling reads.
 */
class ClientDependencies(
    val users: UserRepository,
    val teams: TeamRepository,
    val events: EventRepository,
    val availability: AvailabilityRepository,
    val positions: PositionRepository,
    val assignments: AssignmentRepository,
    val environment: ClientEnvironment = SystemClientEnvironment(),
    val eventAddresses: EventAddressLookup? = null,
    val securedTeam: SchedulingTeam? = null,
    val refreshScheduling: (() -> Unit)? = null,
    val staleSchedulingSince: Flow<Instant?> = flowOf(null),
) {
    /**
     * Creates a fresh profile holder using this graph's profile binding.
     *
     * @param userId Non-blank profile key; input is preserved without normalization.
     * @param scope Screen lifecycle scope and dispatcher; the holder owns only a child job.
     * @return A new observing holder, to close when the screen is disposed.
     * @throws IllegalArgumentException for a blank ID or a scope without a Job.
     */
    fun profile(userId: String, scope: CoroutineScope): ProfileStateHolder {
        requireNonBlankIdentifier(userId, "User")
        return ProfileStateHolder(userId, users, scope)
    }

    /**
     * Creates an independent team-list holder over the session's shared membership data.
     *
     * @param userId Non-blank user whose teams should be observed.
     * @param scope Owning screen lifecycle scope and UI dispatcher.
     * @return A fresh holder whose cancellation does not close other holders.
     * @throws IllegalArgumentException for a blank ID or a scope without a Job.
     */
    fun teams(userId: String, scope: CoroutineScope): TeamsStateHolder {
        requireNonBlankIdentifier(userId, "User")
        return TeamsStateHolder(userId, teams, scope)
    }

    /**
     * Creates a roster holder using the same team binding as other session holders.
     *
     * @param teamId Non-blank team whose memberships should be observed and edited.
     * @param scope Screen lifecycle and dispatcher; cancellation stops the returned holder.
     * @return A fresh roster holder, not a cached screen instance.
     * @throws IllegalArgumentException for a blank ID or a scope without a Job.
     */
    fun roster(teamId: String, scope: CoroutineScope): RosterStateHolder {
        requireNonBlankIdentifier(teamId, "Team")
        return RosterStateHolder(teamId, teams, scope)
    }

    /**
     * Creates a holder for draft and published events in a single team.
     *
     * @param teamId Non-blank owning team ID; this is not an authorization credential.
     * @param scope Screen lifecycle scope on the intended UI dispatcher.
     * @return A fresh event holder sharing this graph's event repository.
     * @throws IllegalArgumentException for a blank ID or a scope without a Job.
     */
    fun events(teamId: String, scope: CoroutineScope): EventsStateHolder {
        requireNonBlankIdentifier(teamId, "Team")
        return EventsStateHolder(teamId, events, scope)
    }

    /**
     * Creates a holder for the team's scheduling responsibilities.
     *
     * @param teamId Non-blank owning team ID.
     * @param scope Screen lifecycle scope and dispatcher, retained only by the holder.
     * @return A fresh positions holder over the stable session binding.
     * @throws IllegalArgumentException for a blank ID or a scope without a Job.
     */
    fun positions(teamId: String, scope: CoroutineScope): PositionsStateHolder {
        requireNonBlankIdentifier(teamId, "Team")
        return PositionsStateHolder(teamId, positions, scope)
    }

    /**
     * Creates a holder for explicit declarations belonging to one team/user pair.
     *
     * @param teamId Non-blank team scope.
     * @param userId Non-blank declaring user ID; membership is checked by the repository.
     * @param scope Screen lifecycle scope and dispatcher.
     * @return A fresh holder sharing session availability and membership data.
     * @throws IllegalArgumentException for either blank ID or a scope without a Job.
     */
    fun availability(teamId: String, userId: String, scope: CoroutineScope): AvailabilityStateHolder {
        requireNonBlankIdentifier(teamId, "Team")
        requireNonBlankIdentifier(userId, "User")
        return AvailabilityStateHolder(teamId, userId, availability, scope)
    }

    /**
     * Creates an event-slot holder over the graph's assignment binding.
     *
     * @param eventId Non-blank parent event ID.
     * @param scope Screen lifecycle scope on its UI dispatcher.
     * @return A fresh holder; writes are observed by other holders using this graph.
     * @throws IllegalArgumentException for a blank ID or a scope without a Job.
     */
    fun assignments(eventId: String, scope: CoroutineScope): AssignmentsStateHolder {
        requireNonBlankIdentifier(eventId, "Event")
        return AssignmentsStateHolder(eventId, assignments, scope)
    }

    /**
     * Creates a member-response holder without selecting a global current user.
     *
     * @param userId Non-blank member ID explicitly bound for this screen.
     * @param scope Screen lifecycle scope and dispatcher.
     * @return A fresh member-assignment holder sharing the graph's assignment binding.
     * @throws IllegalArgumentException for a blank ID or a scope without a Job.
     */
    fun myAssignments(userId: String, scope: CoroutineScope): MyAssignmentsStateHolder {
        requireNonBlankIdentifier(userId, "User")
        return MyAssignmentsStateHolder(userId, assignments, scope)
    }

    /** Explicit factory entry points; no global container is started or mutated. */
    companion object {
        /**
         * Creates one API-backed graph for an application session.
         * @param baseUrl HTTP or HTTPS scheduling API origin.
         * @param environment Clock and time-zone adapter used by the screen holders.
         * @return A graph whose repositories share a connection and refresh after successful writes.
         */
        fun remote(baseUrl: String, environment: ClientEnvironment = SystemClientEnvironment()): ClientDependencies {
            return remote(SchedulingHttp(baseUrl), environment)
        }

        /** Binds all remote repositories to the supplied account-scoped HTTP connection. */
        internal fun remote(
            http: SchedulingHttp,
            environment: ClientEnvironment = SystemClientEnvironment(),
            activeTeam: SchedulingTeam? = null,
        ): ClientDependencies {
            val directory = RemoteDirectory(http)
            val events = RemoteEvents(http, directory, activeTeam?.id)
            return ClientDependencies(directory, directory, events, RemoteAvailability(http, events, directory, activeTeam),
                directory, RemoteAssignments(http, events, activeTeam), environment,
                RemoteEventAddressLookup(http, activeTeam?.id), activeTeam, if (http.secured) http::invalidate else null,
                http.persisted?.staleSince ?: flowOf(null))
        }

        /**
         * Creates a graph whose six repository views share one isolated in-memory store.
         *
         * @param seed Snapshot copied and validated by the store; defaults to empty data.
         * @param environment Time/zone port retained by this session; not consulted while seeding records.
         * @return A new session graph, independent from every previously created graph.
         * @throws IllegalArgumentException for duplicate IDs or invalid seed references.
         */
        fun local(
            seed: LocalRepositoryData = LocalRepositoryData(),
            environment: ClientEnvironment = SystemClientEnvironment(),
        ): ClientDependencies {
            val repositories = InMemoryRepositories(seed, environment::now)
            return ClientDependencies(
                repositories.users, repositories.teams, repositories.events,
                repositories.availability, repositories.positions, repositories.assignments,
                environment,
            )
        }

        /**
         * Builds the Phase 2 graph with deterministic fictional profiles and scheduling data.
         *
         * @param environment Device context to expose; demo record dates do not depend on it.
         * @return A fresh local session graph seeded without clocks, credentials, or randomness.
         */
        fun demo(environment: ClientEnvironment = SystemClientEnvironment()): ClientDependencies =
            local(DemoRepositoryData.create(), environment)

        /**
         * Creates the app-launch fake graph with three upcoming Home assignments.
         * @param environment Clock and zone sampled to seed fictional future dates once.
         * @return Independent local graph; deterministic repository fixtures remain unchanged.
         */
        fun appDemo(environment: ClientEnvironment = SystemClientEnvironment()): ClientDependencies =
            local(appDemoData(environment), environment)
    }
}
