package org.cenanaec.shared.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.coroutines.test.runTest
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.platform.system.SystemClientEnvironment

/** Deterministic tests for the time/zone port and its session-graph bindings. */
class ClientEnvironmentTest {
    private val first = Instant.parse("2026-11-01T07:30:00Z")
    private val second = Instant.parse("2026-11-01T08:30:00Z")

    /**
     * Confirms a fixed environment retains its exact instant and explicit zone across reads.
     * No device time or zone is read, so the result is independent of machine settings.
     */
    @Test
    fun fixedEnvironmentAlwaysReturnsTheScenarioValues() {
        val zone = TimeZone.of("America/Edmonton")
        val environment = FixedClientEnvironment(first, zone)
        repeat(3) {
            assertEquals(first, environment.now())
            assertEquals(zone, environment.currentTimeZone())
        }
    }

    /**
     * Changes the injected clock and zone provider between calls. The live adapter must
     * delegate each read instead of caching construction-time context or normalizing time.
     */
    @Test
    fun systemAdapterReadsTheInjectedSourcesOnEveryCall() {
        var instant = first
        val clock = object : Clock {
            /**
             * Supplies the instant selected by this test rather than a device clock.
             *
             * @return The currently selected deterministic instant.
             */
            override fun now(): Instant = instant
        }
        var zone = TimeZone.of("America/Edmonton")
        var zoneReads = 0
        val environment = SystemClientEnvironment(clock) { zoneReads++; zone }
        assertEquals(first, environment.now())
        assertEquals(zone, environment.currentTimeZone())
        instant = second
        zone = TimeZone.UTC
        assertEquals(second, environment.now())
        assertEquals(TimeZone.UTC, environment.currentTimeZone())
        assertEquals(2, zoneReads)
        // Wall-clock corrections may go backward and must not be silently clamped.
        instant = first
        assertEquals(first, environment.now())
    }

    /**
     * Makes the injected provider fail and verifies the original exception escapes.
     * The adapter must not hide a broken source by inventing a fallback time zone.
     */
    @Test
    fun providerFailuresAreNotSilentlyReplacedWithAnotherZone() {
        val expected = IllegalStateException("Zone source failed")
        val environment = SystemClientEnvironment(timeZoneProvider = { throw expected })
        assertSame(expected, assertFailsWith<IllegalStateException> { environment.currentTimeZone() })
    }

    /**
     * Supplies a fixed environment to both graph factories. They must retain the exact
     * binding and keep seeded record dates independent of that environment's current time.
     */
    @Test
    fun sessionGraphsRetainTheExplicitEnvironmentWithoutChangingDemoDates() = runTest {
        val early = FixedClientEnvironment(first, TimeZone.UTC)
        val late = FixedClientEnvironment(Instant.parse("2040-01-01T00:00:00Z"), TimeZone.of("Asia/Tokyo"))
        val demo = ClientDependencies.demo(early)
        val empty = ClientDependencies.local(environment = late)
        assertSame(early, demo.environment)
        assertSame(late, empty.environment)
        assertEquals(first, demo.environment.now())
        assertEquals(TimeZone.of("Asia/Tokyo"), empty.environment.currentTimeZone())
        assertEquals(demo.events.getEvent("service-1"), ClientDependencies.demo(late).events.getEvent("service-1"))
        val custom = ClientDependencies(
            demo.users, demo.teams, demo.events, demo.availability, demo.positions, demo.assignments, late,
        )
        assertSame(late, custom.environment)
    }

    /**
     * Checks graph defaults install fresh system adapters without needing global startup.
     * The test inspects bindings only and makes no assertions about live device timestamps.
     */
    @Test
    fun defaultGraphsUseIndependentSystemAdapterBindings() {
        val firstGraph = ClientDependencies.demo()
        val secondGraph = ClientDependencies.demo()
        assertIs<SystemClientEnvironment>(firstGraph.environment)
        assertNotSame(firstGraph.environment, secondGraph.environment)
    }
}
