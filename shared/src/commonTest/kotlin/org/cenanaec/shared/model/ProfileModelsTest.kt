package org.cenanaec.shared.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Behavioral tests for profile validation and team-scoped identity/roles.
 *
 * Fixtures use deterministic IDs and timestamps. Assertions specify observable outcomes
 * rather than relying on external services or production credentials.
 */
class ProfileModelsTest {
    /**
     * Checks whitespace-only ID rejection while allowing both readable local IDs and backend-style UUID strings. The model must not impose a backend-specific identifier format.
     */
    @Test
    fun blankIdentifiersAreRejectedWithoutRequiringBackendSpecificFormats() {
        for (value in listOf("", " ", "\t\n")) {
            assertFailsWith<IllegalArgumentException> { UserId(value) }
            assertFailsWith<IllegalArgumentException> { TeamId(value) }
            assertFailsWith<IllegalArgumentException> { EventId(value) }
        }
        assertEquals("local-user-1", UserId("local-user-1").value)
        assertEquals("550e8400-e29b-41d4-a716-446655440000", TeamId("550e8400-e29b-41d4-a716-446655440000").value)
    }

    /**
     * Exercises optional email profiles, Unicode display names, and constructor/copy validation. Blank required names and non-null blank emails must fail without excluding profiles lacking contact data.
     */
    @Test
    fun profilesSupportMembersWithoutAnEmailButRejectBlankProfileFields() {
        val user = User(UserId("user-1"), "Joséphine 李")
        assertNull(user.email)
        assertFailsWith<IllegalArgumentException> { user.copy(displayName = "\t") }
        assertFailsWith<IllegalArgumentException> { user.copy(email = " ") }
        assertFailsWith<IllegalArgumentException> { Team(TeamId("team-1"), "\n") }
    }

    /**
     * Copies a profile with changed presentation/contact data and checks that its stable ID survives. The original profile must retain its previous fields.
     */
    @Test
    fun profileUpdatesPreserveIdentityAndLeaveTheOriginalUnchanged() {
        val original = User(UserId("user-1"), "Jospin", "jospin@example.com")
        val updated = original.copy(displayName = "Jospin M.", email = null)
        assertEquals(original.id, updated.id)
        assertEquals("Jospin", original.displayName)
        assertEquals("jospin@example.com", original.email)
        assertNull(updated.email)
    }

    /**
     * Builds two memberships for one user and looks up their roles by team. Leadership in one team must not elevate the same user in another.
     */
    @Test
    fun leadershipIsScopedToAMembershipRatherThanTheUserProfile() {
        val userId = UserId("user-1")
        val worship = TeamMembership(userId, TeamId("worship"), TeamRole.LEADER)
        val welcome = TeamMembership(userId, TeamId("welcome"))
        val rolesByTeam = listOf(worship, welcome).associate { it.teamId to it.role }

        assertEquals(TeamRole.LEADER, rolesByTeam[TeamId("worship")])
        assertEquals(TeamRole.MEMBER, rolesByTeam[TeamId("welcome")])
    }
}
