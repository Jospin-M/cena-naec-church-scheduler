package org.cenanaec.shared.repository.local

import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import org.cenanaec.shared.model.*

/**
 * Input snapshot for creating an isolated local repository bundle.
 * Collections default to empty and are copied/indexed when the store is constructed.
 * This input container alone does not validate referential integrity; construction of
 * InMemoryRepositories rejects duplicates, dangling references, and inconsistent teams.
 *
 * @property users Initial profiles.
 * @property teams Initial owning teams.
 * @property memberships Initial unique team/user relationships.
 * @property events Initial occurrences, including draft or published states.
 * @property positions Initial scheduling responsibilities.
 * @property availability Initial explicit declarations for valid members.
 * @property assignments Initial slots, which may include previously recorded responses.
 */
data class LocalRepositoryData(
    val users: List<User> = emptyList(),
    val teams: List<Team> = emptyList(),
    val memberships: List<TeamMembership> = emptyList(),
    val events: List<Event> = emptyList(),
    val positions: List<Position> = emptyList(),
    val availability: List<Availability> = emptyList(),
    val assignments: List<Assignment> = emptyList(),
)

/**
 * Factory for reproducible fictional client data.
 *
 * Every call uses the same IDs, timestamps, and example.com addresses; no real credentials
 * or device-clock assumptions are introduced. Use an empty LocalRepositoryData for blank storage.
 */
object DemoRepositoryData {
    /**
     * Builds a fresh deterministic demo dataset for local screens and tests.
     * It includes fictional member/leader profiles, one team, published/draft services, a
     * position, explicit availability, and filled/unfilled slots. Dates and IDs are constants;
     * this function does not read the clock, generate randomness, or store authentication data.
     *
     * @return A new seed bundle; constructing repositories from it creates an independent store.
     */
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
