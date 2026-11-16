package org.cenanaec.shared.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.cenanaec.shared.repository.local.DemoRepositoryData

/**
 * Shared validation-contract tests for plain String ID fields in all domain models.
 * Each factory exercises a model constructor or copy, detecting missing validation
 * without relying on standalone wrapper classes or a particular backend key format.
 */
class IdentifierTest {
    private val seed = DemoRepositoryData.create()
    private val event = seed.events.first()
    private val position = seed.positions.single()
    private val availability = seed.availability.single()
    private val assignment = seed.assignments.first()
    private val identifiers: List<Pair<String, (String) -> String>> = listOf(
        "User" to { value: String -> User(value, "Member").id },
        "Team" to { value: String -> Team(value, "Team").id },
        "User" to { value: String -> TeamMembership(value, "team").userId },
        "Team" to { value: String -> TeamMembership("member", value).teamId },
        "Event" to { value: String -> event.copy(id = value).id },
        "Team" to { value: String -> event.copy(teamId = value).teamId },
        "Position" to { value: String -> position.copy(id = value).id },
        "Team" to { value: String -> position.copy(teamId = value).teamId },
        "Availability" to { value: String -> availability.copy(id = value).id },
        "User" to { value: String -> availability.copy(userId = value).userId },
        "Team" to { value: String -> availability.copy(teamId = value).teamId },
        "Assignment" to { value: String -> assignment.copy(id = value).id },
        "Event" to { value: String -> assignment.copy(eventId = value).eventId },
        "Position" to { value: String -> assignment.copy(positionId = value).positionId },
        "User" to { value: String -> assignment.copy(userId = value).userId!! },
    )

    /**
     * Tries empty, ASCII-whitespace, and Unicode-whitespace input in every ID field.
     * Model construction/copy must reject these with the field's entity-specific message.
     */
    @Test
    fun blankModelIdentifiersAreRejectedWithTheCorrectDiagnostic() {
        for ((entityName, create) in identifiers) {
            for (value in listOf("", " ", "\t\n", "\u2003")) {
                val error = assertFailsWith<IllegalArgumentException> { create(value) }
                assertEquals("$entityName ID must not be blank", error.message)
            }
        }
    }

    /**
     * Checks local keys, UUID-like strings, Unicode, and padded non-blank identifiers.
     * Model fields must preserve accepted values so repository lookup keys remain stable.
     */
    @Test
    fun opaqueStringIdentifiersArePreservedWithoutNormalization() {
        val values = listOf("local-1", "550e8400-e29b-41d4-a716-446655440000", "équipe-1", " key-1 ")
        for ((_, create) in identifiers) {
            for (value in values) assertEquals(value, create(value))
        }
    }

    /**
     * Null still represents an unfilled slot. A blank non-null assignee must fail model
     * validation instead of creating a second, ambiguous representation of no assignee.
     */
    @Test
    fun unfilledAssignmentsUseNullRatherThanABlankUserIdentifier() {
        assertEquals(null, assignment.assignTo(null).userId)
        assertFailsWith<IllegalArgumentException> { assignment.assignTo(" ") }
    }
}
