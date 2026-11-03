package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import org.cenanaec.shared.model.User
import org.cenanaec.shared.model.UserId
import org.cenanaec.shared.repository.UserRepository

class ProfileStateHolder(
    private val userId: UserId,
    private val repository: UserRepository,
    scope: CoroutineScope,
) : RepositoryStateHolder<User>(scope, { repository.observeUser(userId) }) {
    fun save(user: User) = guardedMutation(user.id == userId) { repository.saveUser(user) }
}
