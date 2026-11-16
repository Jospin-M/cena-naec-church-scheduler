package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.model.User
import org.cenanaec.shared.repository.RepositoryResult

/** Profile and role in the selected team. */
data class RosterPerson(val profile: User, val role: TeamRole)

/**
 * Observes one team's memberships and the matching live profiles. When membership changes, the
 * old profile subscriptions are cancelled. Closing the holder cancels all reads.
 * @param dependencies Existing session graph.
 * @param teamId Active team identity.
 * @param scope UI-owned scope with a Job.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TeamRosterStateHolder(dependencies: ClientDependencies, teamId: String, scope: CoroutineScope) :
    RepositoryStateHolder<List<RosterPerson>>(scope, {
        dependencies.teams.observeMembers(teamId).flatMapLatest { result ->
            when (result) {
                is RepositoryResult.Failure -> flowOf(result)
                is RepositoryResult.Success -> {
                    val memberships = result.value
                    if (memberships.isEmpty()) {
                        flowOf(RepositoryResult.Success(emptyList()))
                    } else {
                        combine(memberships.map { dependencies.users.observeUser(it.userId) }) { profiles ->
                            val failure = profiles.filterIsInstance<RepositoryResult.Failure>().firstOrNull()
                            failure ?: RepositoryResult.Success(memberships.mapIndexed { index, membership ->
                                RosterPerson((profiles[index] as RepositoryResult.Success).value, membership.role)
                            })
                        }
                    }
                }
            }
        }
    })
