package org.cenanaec.shared.platform

import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/**
 * Device time context exposed to shared client features without SDK objects or globals.
 *
 * Consumers receive this boundary from their session graph. Implementations may read
 * live device settings or return deterministic test values. No Android Context, Apple
 * Foundation object, dispatcher, or platform clock type appears in the contract.
 */
interface ClientEnvironment {
    /**
     * Reads the current wall-clock instant through the injected environment.
     *
     * This is not a monotonic timer: device clock adjustments may move time backward.
     * Reads must not block, launch jobs, or modify repository data.
     *
     * @return The current instant according to this environment's clock.
     */
    fun now(): Instant

    /**
     * Reads the current display/input time zone without exposing platform settings APIs.
     *
     * Live implementations must not permanently cache the device zone, since settings
     * may change during a session. Persisted events still retain their explicit zones.
     *
     * @return The environment's current time zone for a new read or editing operation.
     */
    fun currentTimeZone(): TimeZone
}
