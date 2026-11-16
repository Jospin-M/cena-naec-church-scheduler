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
     * Exercises optional email profiles, Unicode display names, and constructor/copy validation. Blank required names and non-null blank emails must fail without excluding profiles lacking contact data.
     */
    @Test
    fun profilesSupportMembersWithoutAnEmailButRejectBlankProfileFields() {
        val user = User("user-1", "Joséphine 李")
        assertNull(user.email)
        assertFailsWith<IllegalArgumentException> { user.copy(displayName = "\t") }
        assertFailsWith<IllegalArgumentException> { user.copy(email = " ") }
        assertFailsWith<IllegalArgumentException> { Team("team-1", "\n") }
    }

    /**
     * Copies a profile with changed presentation/contact data and checks that its stable ID survives. The original profile must retain its previous fields.
     */
    @Test
    fun profileUpdatesPreserveIdentityAndLeaveTheOriginalUnchanged() {
        val original = User("user-1", "Jospin", "jospin@example.com")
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
        val userId = "user-1"
        val worship = TeamMembership(userId, "worship", TeamRole.LEADER)
        val welcome = TeamMembership(userId, "welcome")
        val rolesByTeam = listOf(worship, welcome).associate { it.teamId to it.role }

        assertEquals(TeamRole.LEADER, rolesByTeam["worship"])
        assertEquals(TeamRole.MEMBER, rolesByTeam["welcome"])
    }
}
