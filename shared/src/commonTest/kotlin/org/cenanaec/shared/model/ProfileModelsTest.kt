package org.cenanaec.shared.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ProfileModelsTest {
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

    @Test
    fun profilesSupportMembersWithoutAnEmailButRejectBlankProfileFields() {
        val user = User(UserId("user-1"), "Joséphine 李")
        assertNull(user.email)
        assertFailsWith<IllegalArgumentException> { user.copy(displayName = "\t") }
        assertFailsWith<IllegalArgumentException> { user.copy(email = " ") }
        assertFailsWith<IllegalArgumentException> { Team(TeamId("team-1"), "\n") }
    }

    @Test
    fun profileUpdatesPreserveIdentityAndLeaveTheOriginalUnchanged() {
        val original = User(UserId("user-1"), "Jospin", "jospin@example.com")
        val updated = original.copy(displayName = "Jospin M.", email = null)
        assertEquals(original.id, updated.id)
        assertEquals("Jospin", original.displayName)
        assertEquals("jospin@example.com", original.email)
        assertNull(updated.email)
    }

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
