package org.cenanaec.shared.repository.remote

import io.ktor.http.HttpMethod
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.cenanaec.shared.repository.EventAddressLookup
import org.cenanaec.shared.repository.EventAddressSuggestion

/** Shares the scheduling connection for address queries without refreshing scheduling data. */
internal class RemoteEventAddressLookup(
    private val http: SchedulingHttp,
    teamId: String? = null,
) : EventAddressLookup {
    private val path = teamId?.let { listOf("teams", it, "event-addresses") } ?: listOf("event-addresses")
    /** Queries the backend for [input] within [sessionToken], propagating cancellation. */
    override suspend fun suggest(input: String, sessionToken: String) =
        http.request(HttpMethod.Post, path + "suggestions", buildJsonObject {
            put("input", input)
            put("sessionToken", sessionToken)
        }, refreshOnSuccess = false) { json ->
            json.rows().take(5).map { EventAddressSuggestion(it.text("placeId"), it.text("label")) }
        }

    /** Requests the formatted address for [placeId] and closes [sessionToken], propagating cancellation. */
    override suspend fun resolve(placeId: String, sessionToken: String) =
        http.request(HttpMethod.Post, path + "resolve", buildJsonObject {
            put("placeId", placeId)
            put("sessionToken", sessionToken)
        }, refreshOnSuccess = false) { json -> json.row().text("formattedAddress") }
}
