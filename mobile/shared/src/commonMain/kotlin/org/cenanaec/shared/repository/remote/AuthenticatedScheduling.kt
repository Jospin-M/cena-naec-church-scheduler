package org.cenanaec.shared.repository.remote

import io.ktor.http.HttpMethod
import kotlinx.serialization.json.*
import org.cenanaec.shared.platform.system.SystemClientEnvironment
import org.cenanaec.shared.repository.cache.SchedulingCacheDao

/** A team the API has authorized for the current account. */
data class SchedulingTeam(val id: String, val name: String, val memberId: String?, val canManage: Boolean)

/** Scheduling identity and authorized team choices returned by the API. */
data class SchedulingAccount(val userId: String, val teams: List<SchedulingTeam>)

/** Owns an isolated set of repositories and connections for one access token. */
class AuthenticatedScheduling(baseUrl: String, accessToken: String) {
    internal val http = SchedulingHttp(baseUrl, accessToken = accessToken)
    val reauthentication = http.reauthentication

    /**
     * Selects the Room scope after the API resolves an account and its authorized team.
     * @param cache App-local scheduling DAO.
     * @param accountId Authenticated application account.
     * @param team Authorized active team.
     */
    fun useCache(cache: SchedulingCacheDao, accountId: String, team: SchedulingTeam) {
        val environment = SystemClientEnvironment()
        http.attachCache(cache, accountId, team) { environment.now().toEpochMilliseconds() }
    }

    /** Disables cached fallback and purges account snapshots before explicit session exit. */
    suspend fun clearCache() {
        http.persisted?.clear(endSession = true)
    }

    /** Loads the identity and capabilities associated with this access token. */
    suspend fun account() = http.request(HttpMethod.Get, listOf("me")) { payload ->
        val row = payload.row()
        SchedulingAccount(row.text("userId"), row.getValue("teams").jsonArray.map { entry ->
            val team = entry.jsonObject
            SchedulingTeam(
                team.text("teamId"), team.text("teamName"), team.optional("memberId"),
                team.getValue("canManage").jsonPrimitive.boolean,
            )
        })
    }

    /** Releases the account's network resources when the session ends. */
    fun close() = http.close()
}
