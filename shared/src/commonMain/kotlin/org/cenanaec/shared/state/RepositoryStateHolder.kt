package org.cenanaec.shared.state

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.cenanaec.shared.repository.RepositoryError
import org.cenanaec.shared.repository.RepositoryResult

/**
 * Owns a child scope on the caller's dispatcher. Call refresh/close on the owning UI
 * dispatcher. The parent lifecycle also cancels all work; closing never cancels the parent.
 */
abstract class RepositoryStateHolder<T : Any>(
    parentScope: CoroutineScope,
    private val observe: () -> Flow<RepositoryResult<T>>,
) {
    private val lifetime = SupervisorJob(requireNotNull(parentScope.coroutineContext[Job]) {
        "A state holder requires a parent lifecycle Job"
    })
    private val scope = CoroutineScope(parentScope.coroutineContext + lifetime)
    private val mutableState = MutableStateFlow(UiState<T>())
    val state = mutableState.asStateFlow()
    private val mutableMutation = MutableStateFlow<MutationState>(MutationState.Idle)
    private val activeMutation = MutableStateFlow<Any?>(null)
    val mutation = mutableMutation.asStateFlow()
    private var observation: Job? = null
    private var generation = 0L

    init {
        refresh()
    }

    /** Re-subscribes after an error or refresh request; an in-flight write is left alone. */
    fun refresh(): Boolean {
        if (!lifetime.isActive) return false
        val current = ++generation
        observation?.cancel()
        mutableState.update { it.copy(isLoading = true, error = null) }
        observation = scope.launch {
            try {
                observe().collect { result ->
                    if (generation == current && lifetime.isActive) {
                        mutableState.update { previous ->
                            when (result) {
                                is RepositoryResult.Success -> UiState(result.value, isLoading = false)
                                is RepositoryResult.Failure -> previous.copy(
                                    isLoading = false, error = UiError.Repository(result.error),
                                )
                            }
                        }
                    }
                }
                if (generation == current && lifetime.isActive && mutableState.value.isLoading) {
                    mutableState.update { it.copy(isLoading = false, error = UiError.Unexpected) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (generation == current && lifetime.isActive) {
                    mutableState.update { it.copy(isLoading = false, error = UiError.Unexpected) }
                }
            }
        }
        return true
    }

    /** Clears a consumed success/error indicator. Running operations cannot be dismissed. */
    fun clearMutation() {
        if (lifetime.isActive) {
            mutableMutation.update { if (it == MutationState.Running) it else MutationState.Idle }
        }
    }

    /** Null means the holder is closed or another write is already running; writes are not queued. */
    protected fun mutate(operation: suspend () -> RepositoryResult<*>): Job? {
        if (!lifetime.isActive) return null
        val token = Any()
        if (!activeMutation.compareAndSet(null, token)) return null
        mutableMutation.value = MutationState.Running
        return scope.launch {
            try {
                val result = operation()
                if (lifetime.isActive) {
                    mutableMutation.value = when (result) {
                        is RepositoryResult.Success -> MutationState.Succeeded
                        is RepositoryResult.Failure -> MutationState.Failed(UiError.Repository(result.error))
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (lifetime.isActive) mutableMutation.value = MutationState.Failed(UiError.Unexpected)
            }
        }.also { job ->
            // Also handles cancellation before the coroutine body starts.
            job.invokeOnCompletion {
                mutableMutation.compareAndSet(MutationState.Running, MutationState.Idle)
                activeMutation.compareAndSet(token, null)
            }
        }
    }

    protected fun guardedMutation(valid: Boolean, operation: suspend () -> RepositoryResult<*>): Job? = mutate {
        if (valid) operation() else RepositoryResult.Failure(RepositoryError.INVALID_INPUT)
    }

    fun close() {
        ++generation
        scope.cancel()
        mutableMutation.value = MutationState.Idle
    }
}
