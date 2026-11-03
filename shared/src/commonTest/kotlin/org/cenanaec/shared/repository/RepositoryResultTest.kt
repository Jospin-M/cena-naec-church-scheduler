package org.cenanaec.shared.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlinx.coroutines.CancellationException
import org.cenanaec.shared.model.User
import org.cenanaec.shared.model.UserId

class RepositoryResultTest {
    @Test
    fun successfulRepositoryDataCanBeMappedToDisplayData() {
        val profile: RepositoryResult<User> = RepositoryResult.Success(User(UserId("member-1"), "Jospin"))
        assertEquals(RepositoryResult.Success("Jospin"), profile.map { it.displayName })
    }

    @Test
    fun aFailureSkipsTheTransformationAndPreservesItsError() {
        val failure: RepositoryResult<User> = RepositoryResult.Failure(RepositoryError.NOT_FOUND)
        assertSame(failure, failure.map { error("Failure must not invoke this transformation") })
    }

    @Test
    fun transformationErrorsRemainVisibleToTheCaller() {
        val exception = IllegalStateException("Broken display mapping")
        val result = RepositoryResult.Success("profile")
        assertSame(exception, assertFailsWith<IllegalStateException> { result.map { throw exception } })
    }

    @Test
    fun cancellationIsNotConvertedIntoARepositoryFailure() {
        val cancellation = CancellationException("Screen closed")
        val result = RepositoryResult.Success("profile")
        assertSame(cancellation, assertFailsWith<CancellationException> { result.map { throw cancellation } })
    }
}
