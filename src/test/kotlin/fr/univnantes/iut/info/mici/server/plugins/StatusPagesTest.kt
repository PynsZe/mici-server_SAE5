package fr.univnantes.iut.info.mici.server.plugins

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.resources.Resource
import io.ktor.server.request.receive
import io.ktor.server.resources.get
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class StatusPagesTest {

    private val rootLogger = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as Logger
    private val logs = ListAppender<ILoggingEvent>()

    @BeforeTest
    fun captureLogs() {
        logs.start()
        rootLogger.addAppender(logs)
    }

    @AfterTest
    fun releaseLogs() {
        rootLogger.detachAppender(logs)
    }

    private fun failingCall(requestId: String? = null, check: suspend (HttpResponse) -> Unit) = testApplication {
        application {
            configureMonitoring()
            configureStatusPages()
            routing {
                get("/failure") { error(SECRET) }
            }
        }
        check(client.get("/failure") { requestId?.let { header(key = HttpHeaders.XRequestId, value = it) } })
    }

    private fun malformedCall(request: suspend HttpClient.() -> HttpResponse) = testApplication {
        application {
            configureSerialization()
            configureResources()
            configureStatusPages()
            routing {
                post("/body") { call.respondText(call.receive<BodyProbe>().name) }
                get<PageProbe> { page -> call.respondText(page.page.toString()) }
            }
        }
        val response = client.request()
        val body = response.bodyAsText()
        assertEquals(expected = HttpStatusCode.BadRequest, actual = response.status)
        assertFalse(body.contains("Exception"), "The answer leaks the exception: $body")
    }

    @Test
    fun `a malformed JSON body answers 400`() = malformedCall {
        post(urlString = "/body") {
            contentType(ContentType.Application.Json)
            setBody("{not json")
        }
    }

    @Test
    fun `a parameter of the wrong type answers 400`() = malformedCall { get(urlString = "/page?page=abc") }

    @Test
    fun `an unexpected error answers 500 without the text of the exception`() = failingCall { response ->
        assertEquals(expected = HttpStatusCode.InternalServerError, actual = response.status)
        assertFalse(response.bodyAsText().contains(SECRET), "The answer leaks the exception: ${response.bodyAsText()}")
    }

    @Test
    fun `a call without request id gets one, in the header and in the answer`() = failingCall { response ->
        val requestId = assertNotNull(response.headers[HttpHeaders.XRequestId])
        assertTrue(requestId.isNotBlank())
        val body = response.bodyAsText()
        assertTrue(body.contains(requestId), "The answer misses the request id: $body")
    }

    @Test
    fun `a call keeps the request id sent by the client`() = failingCall(requestId = "client-id-42") { response ->
        assertEquals(expected = "client-id-42", actual = response.headers[HttpHeaders.XRequestId])
        assertTrue(response.bodyAsText().contains("client-id-42"))
    }

    @Test
    fun `the exception is logged with the request id`() = failingCall(requestId = "client-id-42") { _ ->
        val error = logs.list.singleOrNull { event ->
            event.level == Level.ERROR && event.formattedMessage.contains("client-id-42")
        }
        assertNotNull(error, "No error log with the request id: ${logs.list.map { event -> event.formattedMessage }}")
        assertEquals(expected = SECRET, actual = error.throwableProxy?.message)
    }

    private companion object {
        const val SECRET = "relation \"patient\" does not exist"
    }
}

@Serializable
private data class BodyProbe(val name: String)

@Resource("/page")
private data class PageProbe(val page: Int)
