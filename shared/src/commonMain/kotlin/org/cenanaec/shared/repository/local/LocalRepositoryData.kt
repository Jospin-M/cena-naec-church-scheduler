package org.cenanaec.shared.repository.local

import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import org.cenanaec.shared.model.*

/** Input snapshots are copied and validated when repositories are constructed. */
data class LocalRepositoryData(
    val users: List<User> = emptyList(),
    val teams: List<Team> = emptyList(),
    val memberships: List<TeamMembership> = emptyList(),
    val events: List<Event> = emptyList(),
    val positions: List<Position> = emptyList(),
    val availability: List<Availability> = emptyList(),
    val assignments: List<Assignment> = emptyList(),
)

/** Fixed IDs and dates: no system clock, generated credentials, or random records. */
object DemoRepositoryData {
    fun create(): LocalRepositoryData {
        val leader = User(UserId("leader-1"), "Alex Leader", "alex@example.com")
        val member = User(UserId("member-1"), "Sam Member", "sam@example.com")
        val team = Team(TeamId("worship"), "Worship team")
        val position = Position(PositionId("vocalist"), team.id, "Vocalist")
        val event = Event(
            EventId("service-1"), team.id, "Sunday service",
            Instant.parse("2026-11-08T17:00:00Z"), Instant.parse("2026-11-08T18:30:00Z"),
            TimeZone.of("America/Edmonton"), EventStatus.PUBLISHED,
        )
        return LocalRepositoryData(
            users = listOf(leader, member),
            teams = listOf(team),
            memberships = listOf(
                TeamMembership(leader.id, team.id, TeamRole.LEADER),
                TeamMembership(member.id, team.id),
            ),
            events = listOf(
                event,
                event.copy(
                    id = EventId("service-2"),
                    startsAt = Instant.parse("2026-11-15T17:00:00Z"),
                    endsAt = Instant.parse("2026-11-15T18:30:00Z"),
                    status = EventStatus.DRAFT,
                ),
            ),
            positions = listOf(position),
            availability = listOf(
                Availability(
                    AvailabilityId("availability-1"), member.id, team.id,
                    event.startsAt, event.endsAt, AvailabilityStatus.AVAILABLE,
                ),
            ),
            assignments = listOf(
                Assignment(AssignmentId("assignment-1"), event.id, position.id, member.id),
                Assignment(AssignmentId("assignment-2"), event.id, position.id),
            ),
        )
    }
}
