package org.cenanaec.shared.repository.remote

import io.ktor.http.HttpMethod
import kotlinx.serialization.json.*
import org.cenanaec.shared.di.ClientDependencies

/** A team the API has authorized for the current account. */
data class SchedulingTeam(val id: String, val name: String, val memberId: String?, val canManage: Boolean)

/** Scheduling identity and authorized team choices returned by the API. */
data class SchedulingAccount(val userId: String, val teams: List<SchedulingTeam>)

/** Owns an isolated set of repositories and connections for one access token. */
class AuthenticatedScheduling(baseUrl: String, accessToken: String) {
    private val http = SchedulingHttp(baseUrl, accessToken = accessToken)
    /** Creates screen dependencies for the selected authorized team. */
    fun dependencies(team: SchedulingTeam) = ClientDependencies.remote(http, activeTeam = team)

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
