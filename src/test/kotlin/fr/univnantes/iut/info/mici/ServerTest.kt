package fr.univnantes.iut.info.mici

import fr.univnantes.iut.info.mici.plugins.configureRouting
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

class ServerTest {

    @Test
    fun `health endpoint returns 200`() = testApplication {
        application {
            configureRouting()
        }
        assertEquals(expected = HttpStatusCode.OK, actual = client.get("/_health").status)
    }
}
