package org.cenanaec.shared.platform

import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/**
 * Immutable environment for deterministic scenarios and tests, independent of device settings.
 *
 * @param instant Instant returned on every read; no system clock is consulted.
 * @param timeZone Zone returned on every read; no device zone is consulted.
 */
class FixedClientEnvironment(
    private val instant: Instant,
    private val timeZone: TimeZone,
) : ClientEnvironment {
    /**
     * Supplies the fixed scenario instant without advancing time or causing side effects.
     *
     * @return The exact instant supplied at construction.
     */
    override fun now(): Instant = instant

    /**
     * Supplies the fixed scenario zone, regardless of device configuration changes.
     *
     * @return The zone supplied at construction.
     */
    override fun currentTimeZone(): TimeZone = timeZone
}
