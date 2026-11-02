package org.cenanaec.shared.model

/** A profile, independent of authentication credentials and team-specific permissions. */
data class User(
    val id: UserId,
    val displayName: String,
    val email: String? = null,
) {
    init {
        require(displayName.isNotBlank()) { "User display name must not be blank" }
        require(email == null || email.isNotBlank()) { "Email must be absent or non-blank" }
    }
}
