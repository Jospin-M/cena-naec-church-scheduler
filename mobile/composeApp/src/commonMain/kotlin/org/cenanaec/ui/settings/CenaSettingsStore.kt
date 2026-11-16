package org.cenanaec.ui.settings

/** Platform-owned storage for device-local preferences in the demo app. */
interface CenaSettingsStore {
    /**
     * Reads a saved preference, synchronously on the UI thread.
     * @param key Stable preference key scoped to the demo user.
     * @return Stored value or null if the preference has never been set.
     */
    fun read(key: String): String?

    /**
     * Updates a saved preference from the UI thread.
     * @param key Stable preference key scoped to the demo user.
     * @param value Serialized preference value.
     */
    fun write(key: String, value: String)
}
