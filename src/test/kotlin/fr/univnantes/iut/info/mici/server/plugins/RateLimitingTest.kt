package fr.univnantes.iut.info.mici.server.plugins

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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class RateLimitingTest {

    private fun withLimit(vararg settings: Pair<String, String>, block: suspend (HttpClient) -> Unit) =
        testApplication {
            environment { config = MapApplicationConfig(*settings) }
            application {
                configureRateLimiting()
                routing {
                    limitedPerIp { get(LIMITED) { call.respondText("OK") } }
                    get(FREE) { call.respondText("OK") }
                }
            }
            block(client)
        }

    @Test
    fun `60 requests a minute pass by default, the next one gets 429 with the seconds to wait`() = withLimit { client ->
        repeat(DEFAULT_REQUESTS) {
            assertEquals(expected = HttpStatusCode.OK, actual = client.get(LIMITED).status)
        }

        val refused = client.get(LIMITED)

        assertEquals(expected = HttpStatusCode.TooManyRequests, actual = refused.status)
        val retryAfter = assertNotNull(refused.headers[HttpHeaders.RetryAfter]).toInt()
        assertTrue(retryAfter in 1..DEFAULT_WINDOW_SECONDS, "Retry-After: $retryAfter")
    }

    @Test
    fun `the limit and the window come from the configuration`() =
        withLimit("rateLimit.requests" to "2", "rateLimit.windowSeconds" to "1") { client ->
            repeat(2) { assertEquals(expected = HttpStatusCode.OK, actual = client.get(LIMITED).status) }
            assertEquals(expected = HttpStatusCode.TooManyRequests, actual = client.get(LIMITED).status)

            delay(AFTER_ONE_SECOND)

            assertEquals(expected = HttpStatusCode.OK, actual = client.get(LIMITED).status)
        }

    @Test
    fun `a route outside limitedPerIp is not limited`() = withLimit("rateLimit.requests" to "1") { client ->
        assertEquals(expected = HttpStatusCode.OK, actual = client.get(LIMITED).status)
        assertEquals(expected = HttpStatusCode.TooManyRequests, actual = client.get(LIMITED).status)

        repeat(3) { assertEquals(expected = HttpStatusCode.OK, actual = client.get(FREE).status) }
    }

    private companion object {
        const val LIMITED = "/limited"
        const val FREE = "/free"
        const val DEFAULT_REQUESTS = 60
        const val DEFAULT_WINDOW_SECONDS = 60
        val AFTER_ONE_SECOND = 1100.milliseconds
    }
}
