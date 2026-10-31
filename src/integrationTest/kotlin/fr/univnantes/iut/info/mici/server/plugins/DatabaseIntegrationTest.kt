package fr.univnantes.iut.info.mici.server.plugins

import fr.univnantes.iut.info.mici.server.module
import fr.univnantes.iut.info.mici.server.testing.IntegrationDatabase
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import org.junit.jupiter.api.BeforeEach
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DatabaseIntegrationTest {

    @BeforeEach
    fun resetDatabase() {
        IntegrationDatabase.reset()
    }

    @Test
    fun `migrations apply and validate on an empty database`() {
        val flyway = IntegrationDatabase.flyway()
        flyway.clean()
        assertTrue(flyway.migrate().success)
        assertTrue(flyway.validateWithResult().validationSuccessful)
    }

    @Test
    fun `the server starts with its database and health returns 200`() = testApplication {
        environment { config = IntegrationDatabase.config }
        application { module() }
        assertEquals(expected = HttpStatusCode.OK, actual = client.get("/_health").status)
    }
}
