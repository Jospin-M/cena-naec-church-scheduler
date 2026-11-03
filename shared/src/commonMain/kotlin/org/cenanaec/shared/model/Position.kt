package org.cenanaec.shared.model

/**
 * A team-owned scheduling responsibility such as vocalist or greeter.
 * Positions are distinct from member/leader permission roles. Several assignment slots
 * may reference the same position; this model imposes no capacity or uniqueness policy.
 *
 * @throws IllegalArgumentException if name is blank, including through copy.
 *
 * @property id Stable position identity.
 * @property teamId Owning team, validated by repositories.
 * @property name Non-blank label shown in scheduling forms.
 * @property description Optional explanation of the responsibility.
 */
data class Position(
    val id: PositionId,
    val teamId: TeamId,
    val name: String,
    val description: String? = null,
) {
    init {
        require(name.isNotBlank()) { "Position name must not be blank" }
    }
}
