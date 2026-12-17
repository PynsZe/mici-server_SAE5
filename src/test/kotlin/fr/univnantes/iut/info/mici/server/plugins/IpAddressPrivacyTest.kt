package fr.univnantes.iut.info.mici.server.plugins

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import org.slf4j.LoggerFactory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IpAddressPrivacyTest {

    private val rootLogger = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as Logger
    private val logs = ListAppender<ILoggingEvent>()
    private var rootLevel: Level? = null

    @BeforeTest
    fun captureEveryLog() {
        rootLevel = rootLogger.level
        rootLogger.level = Level.TRACE
        logs.start()
        rootLogger.addAppender(logs)
    }

    @AfterTest
    fun releaseLogs() {
        rootLogger.detachAppender(logs)
        rootLogger.level = rootLevel
    }

    @Test
    fun `no log line holds the address of the caller, even at the most detailed level`() = testApplication {
        environment { config = MapApplicationConfig("rateLimit.requests.limit" to "1", "proxy.trusted" to "true") }
        application {
            configureForwardedHeaders()
            configureMonitoring()
            configureStatusPages()
            configureRateLimiting()
            routing {
                limitedPerIp(IpLimit.REQUESTS) { get(LIMITED) { call.respondText("OK") } }
            }
        }

        val statuses = List(2) { client.get(LIMITED) { header(key = HttpHeaders.XForwardedFor, value = PHONE) }.status }

        assertEquals(expected = listOf(HttpStatusCode.OK, HttpStatusCode.TooManyRequests), actual = statuses)
        assertTrue(logs.list.isNotEmpty(), "No log was captured")
        val leaks = logs.list.filter { event ->
            PHONE in event.formattedMessage ||
                event.mdcPropertyMap.values.any { PHONE in it } ||
                PHONE in event.throwableProxy?.message.orEmpty()
        }
        assertTrue(leaks.isEmpty(), "Logs with the address: ${leaks.map { it.loggerName to it.formattedMessage }}")
    }

    private companion object {
        const val LIMITED = "/limited"
        const val PHONE = "203.0.113.9"
    }
}
