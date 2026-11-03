package org.cenanaec.shared.model

/** A scheduling responsibility, such as vocalist, distinct from a membership permission role. */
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
