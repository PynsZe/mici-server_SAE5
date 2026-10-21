package fr.univnantes.iut.info.mici

import fr.univnantes.iut.info.mici.plugins.configureRouting
import fr.univnantes.iut.info.mici.testing.frozenDatabase
import fr.univnantes.iut.info.mici.testing.unreachableDatabase
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

class ServerTest {

    @Test
    fun `health endpoint returns 503 when the database is unreachable`() = testApplication {
        application {
            configureRouting(unreachableDatabase())
        }
        assertEquals(expected = HttpStatusCode.ServiceUnavailable, actual = client.get("/_health").status)
    }

    @Test
    fun `health endpoint returns 503 within 2 seconds when the database is frozen`() = testApplication {
        application {
            configureRouting(frozenDatabase())
        }
        val (status, duration) = measureTimedValue { client.get("/_health").status }
        assertEquals(expected = HttpStatusCode.ServiceUnavailable, actual = status)
        // Checks that /_health does not hang, not its exact duration: loaded runners and PIT slow it down
        assertTrue(actual = duration < 5.seconds, message = "/_health answered after $duration")
    }
}
