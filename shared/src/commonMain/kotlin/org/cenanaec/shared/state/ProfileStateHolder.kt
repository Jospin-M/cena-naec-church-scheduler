package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import org.cenanaec.shared.model.User
import org.cenanaec.shared.model.UserId
import org.cenanaec.shared.repository.UserRepository

/**
 * Observed profile and mutation state for exactly one user.
 *
 * Observation starts during construction. Close the holder when its owning screen is
 * disposed, or let cancellation of the supplied parent scope stop all child work.
 * A new bound identity requires a new holder. Scope guards are not authorization.
 *
 * @param userId Profile identity bound for the lifetime of this holder.
 * @param repository Profile observation and write boundary.
 * @param scope Lifecycle-bound parent scope with a Job and the intended UI dispatcher.
 */
class ProfileStateHolder(
    private val userId: UserId,
    private val repository: UserRepository,
    scope: CoroutineScope,
) : RepositoryStateHolder<User>(scope, { repository.observeUser(userId) }) {
    /**
     * Requests storage of a user snapshot after checking that the profile ID equals the bound user.
     * New IDs are allowed. A scope mismatch becomes INVALID_INPUT without a repository
     * call; repository validation still determines reference and conflict failures. Successful
     * writes reach read state through observation rather than optimistic snapshot editing.
     *
     * @param user Validated domain snapshot to create or update.
     * @return The mutation Job, or null when another write is active or this holder is closed.
     */
    fun save(user: User) = guardedMutation(user.id == userId) { repository.saveUser(user) }
}
