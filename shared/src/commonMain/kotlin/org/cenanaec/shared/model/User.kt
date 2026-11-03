package org.cenanaec.shared.model

/**
 * Read-only profile data, separate from authentication credentials and team permissions.
 * Names need not be unique. Email is optional; account workflows own syntax checking and verification.
 *
 * Construction and copy apply the same validation.
 * All non-null ID fields use shared non-blank String validation, including through copy.
 *
 * @throws IllegalArgumentException for a blank ID/name or a non-null blank email.
 *
 * @property id Stable profile identity. Uses a non-blank String key.
 * @property displayName Non-blank presentation name, preserved without normalization.
 * @property email Optional non-blank contact address; null means no address is recorded.
 */
data class User(
    val id: String,
    val displayName: String,
    val email: String? = null,
) {
    init {
        requireNonBlankIdentifier(id, "User")
        require(displayName.isNotBlank()) { "User display name must not be blank" }
        require(email == null || email.isNotBlank()) { "Email must be absent or non-blank" }
    }
}
