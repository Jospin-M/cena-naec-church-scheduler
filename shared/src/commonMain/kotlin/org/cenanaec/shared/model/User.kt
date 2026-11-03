package org.cenanaec.shared.model

/**
 * Read-only profile data, separate from authentication credentials and team permissions.
 * Names need not be unique. Email is optional; account workflows own syntax checking and verification.
 *
 * Construction and copy apply the same validation.
 * @throws IllegalArgumentException for a blank display name or a non-null blank email.
 *
 * @property id Stable profile identity.
 * @property displayName Non-blank presentation name, preserved without normalization.
 * @property email Optional non-blank contact address; null means no address is recorded.
 */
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
