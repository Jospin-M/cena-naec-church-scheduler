package org.cenanaec.shared.repository.local

import kotlin.time.Duration.Companion.minutes
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.cenanaec.shared.model.Assignment
import org.cenanaec.shared.model.AssignmentResponse
import org.cenanaec.shared.model.Availability
import org.cenanaec.shared.model.AvailabilityStatus
import org.cenanaec.shared.model.EventStatus
import org.cenanaec.shared.model.TeamMembership
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.model.User
import org.cenanaec.shared.platform.ClientEnvironment

/**
 * Extends the fictional app-launch seed with three future assignments, without altering the
 * deterministic fixture used by repository tests. Adds unassigned draft and past events for
 * the Events list. Dates are anchored once per app graph.
 * @param environment Injected time and zone, sampled at graph creation.
 * @return A fresh seed with fake identities, assigned preview events and unassigned events.
 */
internal fun appDemoData(environment: ClientEnvironment): LocalRepositoryData {
    val seed = DemoRepositoryData.create()
    val zone = environment.currentTimeZone()
    val today = environment.now().toLocalDateTime(zone).date
    val template = seed.events.first()
    val events = listOf("Church Service", "Church Service", "Prayer Service").mapIndexed { index, title ->
        val date = today.plus(1 + index * 7, DateTimeUnit.DAY)
        val start = LocalDateTime(date, LocalTime(10, 0)).toInstant(zone)
        template.copy(id = "service-${index + 1}", title = title, startsAt = start,
            endsAt = start + 120.minutes, timeZone = zone, status = EventStatus.PUBLISHED,
            location = "Example Community Hall",
            description = "Please arrive 30 minutes early.\nWear your usher badge.")
    }
    val position = seed.positions.first().copy(name = "Front Entrance")
    val detailPositions = listOf("Sanctuary Left", "Sanctuary Right", "Rear Entrance").mapIndexed { index, name ->
        position.copy(id = "entrance-${index + 1}", name = name)
    }
    val firstEvent = events.first()
    val draftStart = LocalDateTime(today.plus(4, DateTimeUnit.DAY), LocalTime(10, 0)).toInstant(zone)
    val pastStart = LocalDateTime(today.plus(-7, DateTimeUnit.DAY), LocalTime(10, 0)).toInstant(zone)
    val additionalUsers = listOf(
        User("leader-2", "Jamie Lead"), User("member-2", "Taylor Volunteer"),
        User("member-3", "Morgan Volunteer"), User("member-4", "Casey Volunteer"),
        User("member-5", "Riley Volunteer"), User("member-6", "Jordan Volunteer"),
    )
    return seed.copy(
        users = seed.users.map {
            if (it.id == "member-1") {
                it.copy(displayName = "Sam Member", phoneNumber = "(780) 555-0142")
            } else {
                it.copy(displayName = "Alex Leader")
            }
        } + additionalUsers,
        memberships = seed.memberships + additionalUsers.map {
            TeamMembership(it.id, template.teamId, if (it.id == "leader-2") TeamRole.LEADER else TeamRole.MEMBER)
        },
        events = events + listOf(
            firstEvent.copy(id = "draft-seminar", title = "Seminar", startsAt = draftStart,
                endsAt = draftStart + 120.minutes, status = EventStatus.DRAFT),
            firstEvent.copy(id = "past-service", title = "Evening Service", startsAt = pastStart,
                endsAt = pastStart + 120.minutes),
        ),
        positions = listOf(position) + detailPositions,
        availability = listOf(
            Availability("details-available-member", "member-1", firstEvent.teamId, firstEvent.startsAt, firstEvent.endsAt, AvailabilityStatus.AVAILABLE),
            Availability("details-available-leader", "leader-2", firstEvent.teamId, firstEvent.startsAt, firstEvent.endsAt, AvailabilityStatus.AVAILABLE),
            Availability("details-unavailable-member", "member-4", firstEvent.teamId, firstEvent.startsAt, firstEvent.endsAt, AvailabilityStatus.UNAVAILABLE),
        ),
        assignments = events.mapIndexed { index, event ->
            Assignment("assignment-${index + 1}", event.id, position.id, "member-1", AssignmentResponse.ACCEPTED)
        } + detailPositions.mapIndexed { index, detailPosition ->
            Assignment("details-${index + 1}", firstEvent.id, detailPosition.id, listOf("leader-2", "member-4", null)[index],
                if (index == 1) AssignmentResponse.DECLINED else AssignmentResponse.PENDING)
        },
    )
}
