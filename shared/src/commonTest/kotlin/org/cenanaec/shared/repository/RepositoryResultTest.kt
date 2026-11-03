package org.cenanaec.shared.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlinx.coroutines.CancellationException
import org.cenanaec.shared.model.User
import org.cenanaec.shared.model.UserId

/**
 * Behavioral tests for domain-result projection and exception transparency.
 *
 * Fixtures use deterministic IDs and timestamps. Assertions specify observable outcomes
 * rather than relying on external services or production credentials.
 */
class RepositoryResultTest {
    /**
     * Projects a successful user result into display text. The resulting success must contain the projected data without requiring repository changes.
     */
    @Test
    fun successfulRepositoryDataCanBeMappedToDisplayData() {
        val profile: RepositoryResult<User> = RepositoryResult.Success(User(UserId("member-1"), "Jospin"))
        assertEquals(RepositoryResult.Success("Jospin"), profile.map { it.displayName })
    }

    /**
     * Supplies a transformation that must never run for failure. Mapping must preserve the original failure instance and its category.
     */
    @Test
    fun aFailureSkipsTheTransformationAndPreservesItsError() {
        val failure: RepositoryResult<User> = RepositoryResult.Failure(RepositoryError.NOT_FOUND)
        assertSame(failure, failure.map { error("Failure must not invoke this transformation") })
    }

    /**
     * Throws a specific programming exception from a success projection. Mapping must propagate that same exception rather than wrapping it as a repository error.
     */
    @Test
    fun transformationErrorsRemainVisibleToTheCaller() {
        val exception = IllegalStateException("Broken display mapping")
        val result = RepositoryResult.Success("profile")
        assertSame(exception, assertFailsWith<IllegalStateException> { result.map { throw exception } })
    }

    /**
     * Throws cancellation from a success projection. The same cancellation must escape to preserve structured coroutine cancellation.
     */
    @Test
    fun cancellationIsNotConvertedIntoARepositoryFailure() {
        val cancellation = CancellationException("Screen closed")
        val result = RepositoryResult.Success("profile")
        assertSame(cancellation, assertFailsWith<CancellationException> { result.map { throw cancellation } })
    }
}
