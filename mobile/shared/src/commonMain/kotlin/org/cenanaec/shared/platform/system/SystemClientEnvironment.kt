package org.cenanaec.shared.platform.system

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import org.cenanaec.shared.platform.ClientEnvironment

/**
 * System adapter containing the client boundary's direct clock and device-zone access.
 *
 * Kotlin's portable APIs provide the target implementations, so identical Android/iOS
 * SDK wrappers are unnecessary here. New SDK-only features should have separate ports
 * and platform-source-set adapters rather than expanding this interface arbitrarily.
 *
 * @param clock Wall-clock source; defaults to the system clock and may move backward.
 * @param timeZoneProvider Non-blocking provider called on every zone read, not cached.
 */
class SystemClientEnvironment(
    private val clock: Clock = Clock.System,
    private val timeZoneProvider: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : ClientEnvironment {
    /**
     * Delegates a single wall-clock read to the configured clock without normalization.
     *
     * @return The clock's current instant, including any device clock adjustment.
     */
    override fun now(): Instant = clock.now()

    /**
     * Queries the provider anew so later device setting changes can take effect.
     * Provider exceptions propagate instead of silently selecting another time zone.
     *
     * @return The provider's current zone for this call.
     */
    override fun currentTimeZone(): TimeZone = timeZoneProvider()
}
