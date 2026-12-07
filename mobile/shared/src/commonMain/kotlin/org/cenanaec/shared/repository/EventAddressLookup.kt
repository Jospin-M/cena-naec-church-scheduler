package org.cenanaec.shared.repository

/** An address prediction and its provider identifier for resolving a selection. */
data class EventAddressSuggestion(val placeId: String, val label: String)

/** Remote search used by the event editor. */
interface EventAddressLookup {
    /**
     * Retrieves up to five address predictions in provider order.
     * @param input Trimmed address fragment.
     * @param sessionToken UUID shared by requests for this search.
     * @return Predictions or a repository failure. Coroutine cancellation propagates.
     */
    suspend fun suggest(input: String, sessionToken: String): RepositoryResult<List<EventAddressSuggestion>>

    /**
     * Resolves a selected prediction and finishes its provider session.
     * @param placeId Identifier from the selected prediction.
     * @param sessionToken UUID used to retrieve the prediction.
     * @return Formatted street address or a repository failure. Coroutine cancellation propagates.
     */
    suspend fun resolve(placeId: String, sessionToken: String): RepositoryResult<String>
}
