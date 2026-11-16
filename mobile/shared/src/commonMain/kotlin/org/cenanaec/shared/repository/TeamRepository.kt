package org.cenanaec.shared.repository

import kotlinx.coroutines.flow.Flow
import org.cenanaec.shared.model.Team
import org.cenanaec.shared.model.TeamMembership

/**
 * Team and membership boundary supporting user team lists and team rosters.
 *
 * Implementations return domain models and typed expected failures, not transport DTOs.
 * Observations supply current snapshots; writes validate references atomically and preserve
 * data on failure. List results have deterministic raw-ID order and previously emitted
 * lists must not be mutated. Cancellation and programming defects are not domain failures.
 * These client consistency rules do not replace server-side authorization.
 *
 * @see org.cenanaec.shared.repository.RepositoryResult
 */
interface TeamRepository {
    /**
     * Observes teams containing a membership for the selected user, sorted by raw team ID.
     * Each subscription receives an initial result and later changed snapshots. Missing parents
     * produce NOT_FOUND; existing parents without matches produce a successful empty list.
     * Expected failures are values and may recover on the same subscription. Collection
     * is cancellable; collector failures and cancellation are not converted to domain errors.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param userId User whose memberships determine the returned teams.
     * @return Complete, uniquely identified team snapshots or expected failures.
     */
    fun observeTeams(userId: String): Flow<RepositoryResult<List<Team>>>

    /**
     * Observes membership records for one team, sorted by raw user ID.
     * Role changes replace the existing team/user record rather than adding duplicates.
     * Each subscription receives an initial result and later changed snapshots. Missing parents
     * produce NOT_FOUND; existing parents without matches produce a successful empty list.
     * Expected failures are values and may recover on the same subscription. Collection
     * is cancellable; collector failures and cancellation are not converted to domain errors.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param teamId Team whose membership roster is observed.
     * @return Complete membership snapshots, including successful empty rosters.
     */
    fun observeMembers(teamId: String): Flow<RepositoryResult<List<TeamMembership>>>

    /**
     * Observes the team's sorted email allowlist until collection is cancelled.
     * @param teamId Team owning the allowlist.
     * @return Current normalized addresses or an expected failure.
     */
    fun observeAllowedEmails(teamId: String): Flow<RepositoryResult<List<String>>>

    /**
     * Records local approval for a trimmed, case-normalized email address.
     * Invalid addresses, existing members, and duplicate approvals leave the allowlist intact.
     * @param teamId Team owning the allowlist.
     * @param email Address entered by the leader.
     * @return The normalized address or an expected failure. Cancellation propagates.
     */
    suspend fun allowEmail(teamId: String, email: String): RepositoryResult<String>

    /**
     * Revokes a pending approval independently of membership.
     * @param teamId Team owning the allowlist.
     * @param email Address to normalize and remove.
     * @return Success after removal or an expected failure. Cancellation propagates.
     */
    suspend fun removeAllowedEmail(teamId: String, email: String): RepositoryResult<Unit>

    /**
     * Updates an existing membership only while it still matches the observed role.
     * @param expected Membership observed when the role picker opened.
     * @param updated Replacement role for the same team and user.
     * @return Updated membership, NOT_FOUND if removed, or CONFLICT if changed. Cancellation propagates.
     */
    suspend fun changeMembershipRole(expected: TeamMembership, updated: TeamMembership): RepositoryResult<TeamMembership>


    /**
     * Reads one team snapshot without establishing an observation.
     * A missing ID produces NOT_FOUND and a temporary storage failure produces
     * UNAVAILABLE. The suspending read is non-blocking and propagates cancellation.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param id Stable identity of the requested team.
     * @return The current team, or an expected failure.
     */
    suspend fun getTeam(id: String): RepositoryResult<Team>

    /**
     * Creates or replaces a team by caller-supplied ID.
     * Saving a team does not automatically add memberships or grant leadership.
     * The operation is suspending and must not block the caller thread. Expected storage failures
     * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
     * propagates; it does not roll back a write already committed before cancellation.
     *
     * @param team Team snapshot to store.
     * @return The stored team on success, or an expected failure.
     */
    suspend fun saveTeam(team: Team): RepositoryResult<Team>

    /**
     * Creates or replaces the membership keyed by its team/user pair.
     * Missing team or user references produce INVALID_REFERENCE; saving an existing pair updates its role.
     * The operation is suspending and must not block the caller thread. Expected storage failures
     * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
     * propagates; it does not roll back a write already committed before cancellation.
     *
     * @param membership Relationship and team-scoped role to store.
     * @return The stored membership, or an expected failure.
     */
    suspend fun saveMembership(membership: TeamMembership): RepositoryResult<TeamMembership>

    /**
     * Removes an existing team/user relationship without cascading dependent records.
     * A missing relationship is NOT_FOUND. Availability or assignments for this user in
     * this team prevent removal with CONFLICT; records in other teams do not block it.
     * Successful removal clears this member's default assignments in the same team.
     * The operation is suspending and must not block the caller thread. Expected storage failures
     * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
     * propagates; it does not roll back a write already committed before cancellation.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param teamId Team of the relationship being removed.
     * @param userId User participating in that relationship.
     * @return Success(Unit) after removal, or an expected failure.
     */
    suspend fun removeMembership(teamId: String, userId: String): RepositoryResult<Unit>
}
