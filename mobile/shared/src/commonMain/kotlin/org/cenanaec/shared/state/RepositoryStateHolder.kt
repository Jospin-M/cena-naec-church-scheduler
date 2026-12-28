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
 * Reusable observation and mutation state machine on a caller-supplied dispatcher.
 * It creates a supervised child lifetime, exposes read-only state flows, and starts
 * observation during construction. Expected failures retain previous data; unexpected
 * Exceptions become UiError.Unexpected. Cancellation is never presented as an error.
 * Call refresh and close on the owning UI dispatcher. Closing cancels only this child
 * scope, while parent cancellation also stops the holder.
 *
 * @throws IllegalArgumentException if parentScope has no lifecycle Job.
 *
 * @param T Non-null successful snapshot type; null UiState.data means no success yet.
 * @param parentScope Lifecycle scope whose Job parents the supervised child and whose dispatcher is reused.
 * @param observe Factory producing a fresh cancellable result stream for each observation generation.
 */
abstract class RepositoryStateHolder<T : Any>(
    parentScope: CoroutineScope,
    private val observe: () -> Flow<RepositoryResult<T>>,
) {
    /**
     * Supervised child Job owned by this holder; it is cancelled by close or parent cancellation.
     */
    private val lifetime = SupervisorJob(requireNotNull(parentScope.coroutineContext[Job]) {
        "A state holder requires a parent lifecycle Job"
    })
    /**
     * Child execution scope using the caller's dispatcher and this holder's lifecycle.
     */
    private val scope = CoroutineScope(parentScope.coroutineContext + lifetime)
    /**
     * Private writable source for the public observation state; updates retain data on failure.
     */
    private val mutableState = MutableStateFlow(UiState<T>())
    /**
     * Read-only current observation state. Late collectors receive the latest snapshot immediately.
     */
    val state = mutableState.asStateFlow()
    /**
     * Private writable mutation indicator, independent from the observation state.
     */
    private val mutableMutation = MutableStateFlow<MutationState>(MutationState.Idle)
    /**
     * Atomic identity gate held until a submitted job fully completes, preventing duplicate writes.
     */
    private val activeMutation = MutableStateFlow<Any?>(null)
    /**
     * Read-only mutation progress/result. Completed indicators persist until acknowledged or replaced.
     */
    val mutation = mutableMutation.asStateFlow()
    /**
     * Latest read subscription, cancelled and replaced by refresh.
     */
    private var observation: Job? = null
    /**
     * Owning-dispatcher sequence used to reject writes from stale observation subscriptions.
     */
    private var generation = 0L

    init {
        refresh()
    }

    /**
     * Cancels the old read subscription and starts a new observation generation.
     * Previous successful data is retained, loading is set, and read errors are cleared.
     * Old generations cannot replace newer state. In-flight writes are not cancelled.
     * Call on the owning UI dispatcher.
     *
     * @return True if a new subscription was accepted; false after close or parent cancellation.
     */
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
                                    data = when (result.error) {
                                        RepositoryError.SIGN_IN_REQUIRED, RepositoryError.FORBIDDEN,
                                        RepositoryError.NOT_FOUND, RepositoryError.OFFLINE, RepositoryError.TIMEOUT,
                                        RepositoryError.SERVER_ERROR -> null
                                        else -> previous.data
                                    },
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

    /**
     * Acknowledges a completed write success/error indicator by returning it to Idle.
     * A Running mutation cannot be dismissed, and a closed holder ignores the request.
     * This does not clear read errors, cancel work, or change repository data.
     */
    fun clearMutation() {
        if (lifetime.isActive) {
            mutableMutation.update { if (it == MutationState.Running) it else MutationState.Idle }
        }
    }

    /**
     * Attempts to run one repository mutation in the holder's supervised child scope.
     * An atomic gate rejects duplicates until the accepted job fully completes. Success and
     * expected failures update mutation status; unexpected Exceptions become Unexpected.
     * Cancellation is rethrown and releases the gate without displaying a failure.
     * Repository writes already committed before cancellation are not undone.
     *
     * @param operation Suspending repository call returning its actual result; invoked only for an accepted job.
     * @return The accepted child Job, or null if busy or the lifecycle has ended.
     */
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

    /**
     * Applies a holder-scope check inside an accepted mutation.
     * An invalid scope produces INVALID_INPUT without invoking repository code. Busy/closed
     * holders reject the action in the same way as mutate; this guard is not authorization.
     *
     * @param valid Scope-check result captured when the action is requested.
     * @param operation Repository call to execute only when valid is true.
     * @return The accepted mutation Job, or null when busy or closed.
     */
    protected fun guardedMutation(valid: Boolean, operation: suspend () -> RepositoryResult<*>): Job? = mutate {
        if (valid) operation() else RepositoryResult.Failure(RepositoryError.INVALID_INPUT)
    }

    /**
     * Permanently disposes the holder and invalidates its observation generation.
     * Cancels reads/writes in the child scope, resets mutation status to Idle, and leaves
     * the parent scope running. Retained read data is not cleared. Repeated calls are safe,
     * and later refresh/actions are rejected. Call on the owning UI dispatcher.
     */
    fun close() {
        ++generation
        scope.cancel()
        mutableMutation.value = MutationState.Idle
    }
}
