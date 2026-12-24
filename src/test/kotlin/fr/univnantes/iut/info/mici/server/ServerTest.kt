package fr.univnantes.iut.info.mici.server

import fr.univnantes.iut.info.mici.server.plugins.AppDatabase
import fr.univnantes.iut.info.mici.server.plugins.configureRateLimiting
import fr.univnantes.iut.info.mici.server.plugins.configureRouting
import fr.univnantes.iut.info.mici.server.testing.BusyDispatcher
import fr.univnantes.iut.info.mici.server.testing.FrozenDatabase
import fr.univnantes.iut.info.mici.server.testing.unreachableDatabase
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

class ServerTest {

    @TempDir
    lateinit var catalogFilesDirectory: Path

    @Test
    fun `health endpoint returns 503 when the database is unreachable`() =
        healthCheck(unreachableDatabase()) { status, _ ->
            assertEquals(expected = HttpStatusCode.ServiceUnavailable, actual = status)
        }

    @Test
    fun `health endpoint returns 503 within 2 seconds when the database is frozen`() = FrozenDatabase().use { frozen ->
        healthCheck(frozen.database()) { status, duration ->
            assertEquals(expected = HttpStatusCode.ServiceUnavailable, actual = status)
            assertTrue(actual = frozen.acceptedConnections > 0, message = "The health check never reached the database")
            assertTrue(actual = duration < 2.seconds, message = "/_health answered after $duration")
        }
    }

    @Test
    fun `health endpoint returns 503 within 2 seconds when no thread is free for the check`() =
        BusyDispatcher().use { busy ->
            healthCheck(unreachableDatabase(busy.dispatcher)) { status, duration ->
                assertEquals(expected = HttpStatusCode.ServiceUnavailable, actual = status)
                assertTrue(actual = duration < 2.seconds, message = "/_health answered after $duration")
            }
        }

    // Only /_health is measured: the application is started and its classes loaded beforehand
    private fun healthCheck(database: AppDatabase, check: (status: HttpStatusCode, duration: Duration) -> Unit) {
        try {
            testApplication {
                application {
                    configureRateLimiting()
                    configureRouting(database, catalogFilesDirectory = catalogFilesDirectory)
                }
                startApplication()
                client.get("/warm-up")
                val (status, duration) = measureTimedValue { client.get("/_health").status }
                check(status, duration)
            }
        } finally {
            database.close()
        }
    }
}
