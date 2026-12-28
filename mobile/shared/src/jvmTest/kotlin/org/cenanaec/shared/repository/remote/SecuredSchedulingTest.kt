package org.cenanaec.shared.repository.remote

import androidx.room.Room
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodedPath
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.io.IOException
import org.cenanaec.shared.model.AssignmentResponse
import org.cenanaec.shared.repository.RepositoryError
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.repository.cache.SchedulingCache
import org.cenanaec.shared.repository.cache.openSchedulingCache
import kotlin.test.*
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class SecuredSchedulingTest {
    private val team = SchedulingTeam("team", "Team", "member", false)
    private val event = """{"id":"event","teamId":"team","title":"Service","startsAt":"2030-01-01T10:00:00Z",
        "endsAt":"2030-01-01T11:00:00Z","timeZoneId":"UTC","status":"PUBLISHED"}"""

    /** A secured member response uses the personal projection and never requests the leader collection. */
    @Test
    fun responseUsesOwnScheduleAndAcceptsNoContent() = runBlocking {
        val seen = mutableListOf<HttpRequestData>()
        val http = SchedulingHttp("https://scheduling.test", accessToken = "test-token", engine = MockEngine { request ->
            seen.add(request)
            assertEquals("Bearer test-token", request.headers[HttpHeaders.Authorization])
            when (request.url.encodedPath) {
                "/me/schedule" -> respond("""[{"event":$event,"assignment":{
                    "id":"slot","positionId":"position","memberId":"member","response":"PENDING"}},
                    {"event":${event.replace("\"team\"", "\"other\"")},"assignment":{
                    "id":"other","positionId":"position","memberId":"member","response":"PENDING"}}]""")
                "/teams/team/events/event/assignments/slot/response" -> {
                    assertEquals(HttpMethod.Put, request.method)
                    respond("", HttpStatusCode.NoContent)
                }
                else -> fail("Unexpected request ${request.url.encodedPath}")
            }
        })
        try {
            val assignments = RemoteAssignments(http, RemoteEvents(http, RemoteDirectory(http), team.id), team)
            val slots = assertIs<RepositoryResult.Success<*>>(assignments.observeAssignmentsForUser("member").first()).value
            assertEquals(1, assertIs<List<*>>(slots).size)
            val response = assertIs<RepositoryResult.Success<org.cenanaec.shared.model.Assignment>>(
                assignments.respond("slot", "member", AssignmentResponse.ACCEPTED),
            )
            assertEquals(AssignmentResponse.ACCEPTED, response.value.response)
            assertEquals(listOf(HttpMethod.Get, HttpMethod.Put), seen.map { it.method })
        } finally {
            http.close()
        }
    }

    /** Status mapping distinguishes reauthentication, scoped denial, absence, validation and server errors. */
    @Test
    fun securedStatusMappingSignalsReauthentication() = runBlocking {
        val failures = listOf(
            HttpStatusCode.Unauthorized to RepositoryError.SIGN_IN_REQUIRED,
            HttpStatusCode.Forbidden to RepositoryError.FORBIDDEN,
            HttpStatusCode.NotFound to RepositoryError.NOT_FOUND,
            HttpStatusCode.BadRequest to RepositoryError.INVALID_INPUT,
            HttpStatusCode.Conflict to RepositoryError.CONFLICT,
            HttpStatusCode.ServiceUnavailable to RepositoryError.SERVER_ERROR,
            HttpStatusCode.OK to RepositoryError.INVALID_RESPONSE,
        ).iterator()
        var expected = RepositoryError.UNAVAILABLE
        val http = SchedulingHttp("https://scheduling.test", accessToken = "test-token", engine = MockEngine {
            val (status, error) = failures.next()
            expected = error
            respond("oops", status)
        })
        try {
            repeat(7) {
                val result = http.request(HttpMethod.Get, listOf("me")) { it.row() }
                assertEquals(RepositoryResult.Failure(expected), result)
            }
            assertTrue(http.reauthentication.value)
        } finally {
            http.close()
        }
    }

    /** The disk snapshot survives reopening and is isolated by account, expires, and recovers online. */
    @Test
    fun roomCacheSurvivesReopenAndRejectsOtherAccountsAndExpiredData() = runBlocking {
        val dir = Files.createTempDirectory("cena-room-test")
        val path = dir.resolve("reads.db")
        var now = Instant.parse("2029-12-31T12:00:00Z").toEpochMilliseconds()
        var online = true
        var status = HttpStatusCode.OK
        var payload = "[$event]"
        val availabilityPath = eventPath(team.id) + listOf("event", "availability", "me")

        /** Opens the persistent store and a new secured client for one account. */
        fun session(account: String): Pair<SchedulingCache, SchedulingHttp> {
            val database = openSchedulingCache(Room.databaseBuilder<SchedulingCache>(path.toString()))
            val http = SchedulingHttp("https://scheduling.test", accessToken = "test-token", engine = MockEngine {
                if (!online) throw IOException("offline")
                respond(payload, status)
            })
            http.attachCache(database.reads(), account, team) { now }
            return database to http
        }

        /** Loads the scoped event list through the observed HTTP path. */
        suspend fun read(http: SchedulingHttp) =
            http.observe { http.request(HttpMethod.Get, eventPath(team.id)) { it.rows().map { row -> row.text("id") } } }.first()

        /** Loads the member's declaration through the same scoped cache. */
        suspend fun readAvailability(http: SchedulingHttp) =
            http.observe {
                http.request(HttpMethod.Get, availabilityPath) { it.rows().map { row -> row.text("status") } }
            }.first()

        try {
            val (initial, writer) = session("account-a")
            try {
                assertEquals(RepositoryResult.Success(listOf("event")), read(writer))
                payload = """[{"memberId":"member","status":"AVAILABLE"}]"""
                assertEquals(RepositoryResult.Success(listOf("AVAILABLE")), readAvailability(writer))
            } finally {
                writer.close()
                initial.close()
            }
            online = false
            val (reopened, reader) = session("account-a")
            try {
                assertEquals(RepositoryResult.Success(listOf("event")), read(reader))
                assertEquals(RepositoryResult.Success(listOf("AVAILABLE")), readAvailability(reader))
                assertEquals(Instant.fromEpochMilliseconds(now), reader.persisted?.staleSince?.first())
                val write = reader.request(HttpMethod.Put, availabilityPath) { Unit }
                assertEquals(RepositoryResult.Failure(RepositoryError.OFFLINE), write)
                online = true
                payload = "[]"
                assertEquals(RepositoryResult.Success(emptyList()), read(reader))
                assertNull(reader.persisted?.staleSince?.first())
                online = false
            } finally {
                reader.close()
                reopened.close()
            }
            val (otherDatabase, otherReader) = session("account-b")
            try {
                assertEquals(RepositoryResult.Failure(RepositoryError.OFFLINE), read(otherReader))
            } finally {
                otherReader.close()
                otherDatabase.close()
            }
            val (lastDatabase, lastReader) = session("account-a")
            try {
                now += 25.hours.inWholeMilliseconds
                assertEquals(RepositoryResult.Failure(RepositoryError.OFFLINE), read(lastReader))
                online = true
                payload = "[]"
                assertEquals(RepositoryResult.Success(emptyList()), read(lastReader))
                lastReader.invalidate()
                status = HttpStatusCode.Forbidden
                assertEquals(RepositoryResult.Failure(RepositoryError.FORBIDDEN), read(lastReader))
                lastReader.invalidate()
                online = false
                assertEquals(RepositoryResult.Failure(RepositoryError.OFFLINE), read(lastReader))
            } finally {
                lastReader.close()
                lastDatabase.close()
            }
        } finally {
            dir.toFile().deleteRecursively()
        }
    }
}
