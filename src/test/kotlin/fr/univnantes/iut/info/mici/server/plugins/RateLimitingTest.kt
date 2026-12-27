package fr.univnantes.iut.info.mici.server.plugins

import fr.univnantes.iut.info.mici.server.testing.unreachableDatabase
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.delay
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class RateLimitingTest {

    @TempDir
    lateinit var catalogFilesDirectory: Path

    private fun withLimits(vararg settings: Pair<String, String>, block: suspend (HttpClient) -> Unit) =
        testApplication {
            environment { config = MapApplicationConfig(*settings) }
            application {
                configureRateLimiting()
                routing {
                    limitedPerIp(IpLimit.REQUESTS) { get(LIGHT) { call.respondText("OK") } }
                    limitedPerIp(IpLimit.DOWNLOADS) { get(DOWNLOAD) { call.respondText("OK") } }
                    get(FREE) { call.respondText("OK") }
                }
            }
            block(client)
        }

    private suspend fun assertLimitedAfter(client: HttpClient, path: String, allowed: Int) {
        repeat(allowed) { assertEquals(expected = HttpStatusCode.OK, actual = client.get(path).status, "$path") }
        val refused = client.get(path)
        assertEquals(expected = HttpStatusCode.TooManyRequests, actual = refused.status, "$path")
        val retryAfter = assertNotNull(refused.headers[HttpHeaders.RetryAfter]).toInt()
        assertTrue(retryAfter in 1..DEFAULT_WINDOW_SECONDS, "Retry-After: $retryAfter")
    }

    @Test
    fun `60 light requests a minute pass by default, the next one gets 429 with the seconds to wait`() =
        withLimits { client -> assertLimitedAfter(client = client, path = LIGHT, allowed = 60) }

    @Test
    fun `10 downloads a minute pass by default, the next one gets 429 with the seconds to wait`() =
        withLimits { client -> assertLimitedAfter(client = client, path = DOWNLOAD, allowed = 10) }

    @Test
    fun `each limit has its own counter`() = withLimits { client ->
        assertLimitedAfter(client = client, path = DOWNLOAD, allowed = 10)

        assertLimitedAfter(client = client, path = LIGHT, allowed = 60)
    }

    @Test
    fun `the requests limit and its window come from the configuration`() = withLimits(
        "rateLimit.requests.limit" to "2",
        "rateLimit.requests.windowSeconds" to "1",
    ) { client ->
        assertLimitedAfter(client = client, path = LIGHT, allowed = 2)

        delay(AFTER_ONE_SECOND)

        assertEquals(expected = HttpStatusCode.OK, actual = client.get(LIGHT).status)
    }

    @Test
    fun `the downloads limit and its window come from the configuration`() = withLimits(
        "rateLimit.downloads.limit" to "3",
        "rateLimit.downloads.windowSeconds" to "1",
    ) { client ->
        assertLimitedAfter(client = client, path = DOWNLOAD, allowed = 3)

        delay(AFTER_ONE_SECOND)

        assertEquals(expected = HttpStatusCode.OK, actual = client.get(DOWNLOAD).status)
    }

    @Test
    fun `a route outside limitedPerIp is not limited`() = withLimits("rateLimit.requests.limit" to "1") { client ->
        assertLimitedAfter(client = client, path = LIGHT, allowed = 1)

        repeat(3) { assertEquals(expected = HttpStatusCode.OK, actual = client.get(FREE).status) }
    }

    @Test
    fun `the manifest counts in the requests limit`() = testApplication {
        environment { config = MapApplicationConfig("rateLimit.requests.limit" to "1") }
        application { configureServer(unreachableDatabase(), catalogFilesDirectory = catalogFilesDirectory) }

        // Not 429: the database is unreachable, but the request counts
        assertNotEquals(illegal = HttpStatusCode.TooManyRequests, actual = client.get(MANIFEST).status)

        assertEquals(expected = HttpStatusCode.TooManyRequests, actual = client.get(MANIFEST).status)
    }

    private companion object {
        const val LIGHT = "/light"
        const val DOWNLOAD = "/download"
        const val FREE = "/free"
        const val MANIFEST = "/catalog/v1/manifest"
        const val DEFAULT_WINDOW_SECONDS = 60
        val AFTER_ONE_SECOND = 1100.milliseconds
    }
}
