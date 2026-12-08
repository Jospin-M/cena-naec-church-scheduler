package org.cenanaec.shared.repository.remote

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.*
import org.cenanaec.shared.repository.*
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant

class LiveSchedulingApiTest {
    /**
     * Runs the production repository graph against a seeded local API when configured.
     * Verifies server-owned IDs, atomic editor saves, member responses, and availability clearing.
     */
    @Test
    fun repositoriesRoundTripAnEventAndItsAssignmentOverHttp() = runBlocking {
        val origin = System.getenv("CENA_LIVE_API_URL")
        assumeTrue("Set CENA_LIVE_API_URL to a seeded local API", !origin.isNullOrBlank())
        val dependencies = ClientDependencies.remote(requireNotNull(origin))
        val team = "worship"
        val member = "member-1"
        assertTrue(dependencies.teams.observeMembers(team).first().value().any { it.userId == member })
        assertEquals("Sam Member", dependencies.users.getUser(member).value().displayName)
        assertTrue(dependencies.positions.observePositions(team).first().value().any { it.id == "vocalist" })
        val event = Event("client-draft", team, "Mobile API test", Instant.parse("2030-06-02T16:00:00Z"),
            Instant.parse("2030-06-02T17:00:00Z"), TimeZone.of("America/Edmonton"))
        val before = dependencies.events.observeEvents(team).first().value().map(Event::id)
        val invalid = dependencies.events.saveEventWithAssignments(null, event,
            listOf(EventAssignmentSelection("greeter", null, null, member)))
        assertEquals(RepositoryResult.Failure(RepositoryError.NOT_FOUND), invalid)
        assertEquals(before, dependencies.events.observeEvents(team).first().value().map(Event::id))
        val stored = dependencies.events.saveEventWithAssignments(null, event,
            listOf(EventAssignmentSelection("vocalist", null, null, member))).value()
        assertTrue(stored.id != event.id)
        val replacement = stored.copy(title = "Mobile API updated", description = "Saved preview notes",
            location = "Updated venue")
        val edited = dependencies.events.updateEvent(stored, replacement).value()
        assertEquals(replacement, edited)
        assertEquals(edited, dependencies.events.getEvent(stored.id).value())
        assertEquals(RepositoryResult.Failure(RepositoryError.CONFLICT),
            dependencies.events.updateEvent(stored, stored.copy(title = "Stale update")))

        val slot = dependencies.assignments.observeAssignments(stored.id).first().value().single()
        assertEquals(AssignmentResponse.PENDING, slot.response)
        assertEquals(EventStatus.PUBLISHED, dependencies.events.publishEvent(stored.id).value().status)
        val response = dependencies.assignments.respond(slot.id, member, AssignmentResponse.ACCEPTED).value()
        assertEquals(AssignmentResponse.ACCEPTED, response.response)
        assertTrue(dependencies.assignments.observeAssignmentsForUser(member).first().value().any { it.id == slot.id })

        val declaration = Availability("live-${stored.id}", member, team, edited.startsAt, edited.endsAt,
            AvailabilityStatus.AVAILABLE, eventId = edited.id)
        dependencies.availability.saveAvailability(declaration).value()
        assertTrue(dependencies.availability.observeAvailability(team, member).first().value().any { it.eventId == edited.id })
        dependencies.availability.removeAvailability(declaration.id).value()
        assertFalse(dependencies.availability.observeAvailability(team, member).first().value().any { it.eventId == edited.id })
    }

    /**
     * Extracts a successful server response so failures report the repository category.
     * @return The response value asserted to be a success.
     */
    private fun <T> RepositoryResult<T>.value(): T = assertIs<RepositoryResult.Success<T>>(this).value
}
