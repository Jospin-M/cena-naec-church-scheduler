package org.cenanaec.shared.repository.remote

import com.sun.net.httpserver.HttpServer
import io.ktor.http.HttpMethod
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.cenanaec.shared.repository.RepositoryResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

/** Verifies cache behavior through the same HTTP and observation paths the repositories use. */
class SchedulingHttpCacheTest {
    /** Reopened screens share reads until expiry, while writes invalidate data and direct reads stay fresh. */
    @Test
    fun observationsShareRecentReadsAndRefreshAfterExpiryOrWrite() = runBlocking {
        val reads = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/teams") { exchange ->
            if (exchange.requestMethod == "GET") {
                val body = reads.incrementAndGet().toString().encodeToByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            } else {
                exchange.sendResponseHeaders(204, -1)
                exchange.close()
            }
        }
        server.start()

        try {
            val clock = TestTimeSource()
            val http = SchedulingHttp("http://localhost:${server.address.port}", clock)
            val path = listOf("teams")
            val screen = http.observe { http.request(HttpMethod.Get, path) { it!!.jsonPrimitive.int } }
            assertEquals(List(2) { RepositoryResult.Success(1) }, List(2) { async { screen.first() } }.awaitAll())
            assertEquals(RepositoryResult.Success(1), screen.first())
            assertEquals(RepositoryResult.Success(2), http.request(HttpMethod.Get, path) { it!!.jsonPrimitive.int })
            assertEquals(RepositoryResult.Success(1), screen.first())

            clock += 31.seconds
            assertEquals(RepositoryResult.Success(3), screen.first())
            assertEquals(RepositoryResult.Success(Unit), http.request(HttpMethod.Put, path) { Unit })
            assertEquals(RepositoryResult.Success(4), screen.first())
            assertEquals(4, reads.get())
        } finally {
            server.stop(0)
        }
    }
}
