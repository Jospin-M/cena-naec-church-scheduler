package org.cenanaec.shared.model

/**
 * Enforces the common construction rule for identifier fields in domain models.
 *
 * Identifiers are opaque, non-blank strings: this function does not trim, normalize,
 * parse UUIDs, or allocate new identities. Each model supplies its field's entity label so
 * existing validation diagnostics remain specific to the attempted identifier type.
 * Identifier fields and repository arguments are plain Strings; this shared rule keeps
 * their validation consistent without introducing wrapper types or type aliases.
 *
 * @param value Raw identifier to validate; successful validation leaves it untouched.
 * @param entityName Fixed domain label used only in the exception message, such as User or Team.
 * @throws IllegalArgumentException if value is empty or contains only whitespace.
 */
internal fun requireNonBlankIdentifier(value: String, entityName: String) {
    require(isValidIdentifier(value)) { "$entityName ID must not be blank" }
}

/**
 * Checks the common ID rule without throwing, for repository argument validation.
 *
 * @param value Raw string key to inspect, without trimming or normalization.
 * @return True if at least one character is not whitespace; false for blank keys.
 */
internal fun isValidIdentifier(value: String): Boolean = value.isNotBlank()
