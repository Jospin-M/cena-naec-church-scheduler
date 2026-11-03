package org.cenanaec.shared.state

import org.cenanaec.shared.repository.RepositoryError

sealed interface UiError {
    data class Repository(val error: RepositoryError) : UiError
    data object Unexpected : UiError
}

/** Null data means no successful snapshot yet. Empty collections are successful data. */
data class UiState<T : Any>(
    val data: T? = null,
    val isLoading: Boolean = true,
    val error: UiError? = null,
)

sealed interface MutationState {
    data object Idle : MutationState
    data object Running : MutationState
    data object Succeeded : MutationState
    data class Failed(val error: UiError) : MutationState
}
