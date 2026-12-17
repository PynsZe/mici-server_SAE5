package fr.univnantes.iut.info.mici.server.plugins

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

class ForwardedHeadersTest {

    private fun withOneRequestPerIp(isProxyTrusted: Boolean?, block: suspend (HttpClient) -> Unit) = testApplication {
        val settings = listOfNotNull(
            "rateLimit.requests.limit" to "1",
            isProxyTrusted?.let { "proxy.trusted" to it.toString() },
        )
        environment { config = MapApplicationConfig(*settings.toTypedArray()) }
        application {
            configureForwardedHeaders()
            configureRateLimiting()
            routing {
                limitedPerIp(IpLimit.REQUESTS) { get(LIMITED) { call.respondText("OK") } }
            }
        }
        block(client)
    }

    private suspend fun statusOf(client: HttpClient, forwardedFor: String): HttpStatusCode =
        client.get(LIMITED) { header(key = HttpHeaders.XForwardedFor, value = forwardedFor) }.status

    @Test
    fun `without a trusted proxy, X-Forwarded-For does not change the counted address`() =
        withOneRequestPerIp(isProxyTrusted = null) { client ->
            assertEquals(expected = HttpStatusCode.OK, actual = statusOf(client, PHONE))
            assertEquals(expected = HttpStatusCode.TooManyRequests, actual = statusOf(client, OTHER_PHONE))
        }

    @Test
    fun `a proxy that is not declared trusted is not believed either`() =
        withOneRequestPerIp(isProxyTrusted = false) { client ->
            assertEquals(expected = HttpStatusCode.OK, actual = statusOf(client, PHONE))
            assertEquals(expected = HttpStatusCode.TooManyRequests, actual = statusOf(client, OTHER_PHONE))
        }

    @Test
    fun `behind a trusted proxy, each address has its own limit`() =
        withOneRequestPerIp(isProxyTrusted = true) { client ->
            assertEquals(expected = HttpStatusCode.OK, actual = statusOf(client, PHONE))
            assertEquals(expected = HttpStatusCode.OK, actual = statusOf(client, OTHER_PHONE))
            assertEquals(expected = HttpStatusCode.TooManyRequests, actual = statusOf(client, PHONE))
        }

    @Test
    fun `behind a trusted proxy, an address written by the client before the proxy one is ignored`() =
        withOneRequestPerIp(isProxyTrusted = true) { client ->
            assertEquals(expected = HttpStatusCode.OK, actual = statusOf(client, "$FORGED, $PHONE"))
            assertEquals(expected = HttpStatusCode.TooManyRequests, actual = statusOf(client, "$OTHER_FORGED, $PHONE"))
        }

    private companion object {
        const val LIMITED = "/limited"
        const val PHONE = "203.0.113.1"
        const val OTHER_PHONE = "203.0.113.2"
        const val FORGED = "198.51.100.7"
        const val OTHER_FORGED = "198.51.100.8"
    }
}
