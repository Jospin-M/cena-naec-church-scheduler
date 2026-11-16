package org.cenanaec.shared.model

/**
 * A team-owned scheduling responsibility such as vocalist or greeter.
 * Positions are distinct from member/leader permission roles. Several assignment slots
 * may reference the same position; this model imposes no capacity or uniqueness policy.
 *
 * All non-null ID fields use shared non-blank String validation, including through copy.
 *
 * @throws IllegalArgumentException if an ID or name is blank, including through copy.
 *
 * @property id Stable position identity. Uses a non-blank String key.
 * @property teamId Owning team, validated by repositories. Uses a non-blank String key.
 * @property name Non-blank label shown in scheduling forms.
 * @property description Optional explanation of the responsibility.
 * @property defaultUserId Optional team member preselected for new events.
 */
data class Position(
    val id: String,
    val teamId: String,
    val name: String,
    val description: String? = null,
    val defaultUserId: String? = null,
) {
    init {
        requireNonBlankIdentifier(id, "Position")
        requireNonBlankIdentifier(teamId, "Team")
        require(name.isNotBlank()) { "Position name must not be blank" }
        defaultUserId?.let { requireNonBlankIdentifier(it, "Default assignee") }
    }
}
