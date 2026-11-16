package org.cenanaec.shared.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.repository.local.DemoRepositoryData

/** Verifies fake navigation policy cannot elevate members or cross team boundaries. */
class FakeNavigationSessionTest {
    private val events = DemoRepositoryData.create().events

    /** Members see published current-team events and cannot manage their team. */
    @Test
    fun memberSeesOnlyPublishedEventsInTheirTeam() {
        val session = FakeNavigationSession("member-1", "worship")
        assertTrue(session.canView(events[0]))
        assertFalse(session.canView(events[1]))
        assertFalse(session.canView(events[0].copy(teamId = "other")))
        assertFalse(session.canManage())
    }

    /** Leadership includes drafts only within the active team and never authorizes another team. */
    @Test
    fun leaderCapabilitiesAreTeamScoped() {
        val session = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        assertEquals(2, events.count(session::canView))
        assertTrue(session.canManage())
        assertFalse(session.canManage("other"))
        assertFalse(session.canView(events[1].copy(teamId = "other")))
    }

    /** Constructing or copying a session rejects missing identities rather than granting anonymous capabilities. */
    @Test
    fun blankContextIsRejected() {
        assertFailsWith<IllegalArgumentException> { FakeNavigationSession(" ", "worship") }
        assertFailsWith<IllegalArgumentException> { FakeNavigationSession("member-1", "") }
        assertFailsWith<IllegalArgumentException> { FakeNavigationSession("member-1", "worship").copy(teamId = " ") }
    }
}
