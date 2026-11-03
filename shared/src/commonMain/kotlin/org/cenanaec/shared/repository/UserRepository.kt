package org.cenanaec.shared.repository

import kotlinx.coroutines.flow.Flow
import org.cenanaec.shared.model.User
import org.cenanaec.shared.model.UserId

/** Profile storage only; no credentials, sessions, or authentication workflow. See docs/repository-contracts.md. */
interface UserRepository {
    fun observeUser(id: UserId): Flow<RepositoryResult<User>>

    suspend fun getUser(id: UserId): RepositoryResult<User>

    /** Creates or replaces a profile by ID. */
    suspend fun saveUser(user: User): RepositoryResult<User>
}
