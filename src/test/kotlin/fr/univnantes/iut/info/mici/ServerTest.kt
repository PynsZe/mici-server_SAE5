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
        assertEquals(HttpStatusCode.OK, client.get("/_health").status)
    }
        @Test
    fun ciMustFailOnBrokenTest() {
        assertEquals(1, 2)
    }
}
