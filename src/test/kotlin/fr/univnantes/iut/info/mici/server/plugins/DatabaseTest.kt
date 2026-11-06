package fr.univnantes.iut.info.mici.server.plugins

import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith

class DatabaseTest {

    @Test
    fun `the server does not start when PostgreSQL is unreachable`() {
        val error = assertFailsWith<IllegalStateException> {
            testApplication {
                environment {
                    config = MapApplicationConfig(
                        "postgres.url" to "jdbc:postgresql://localhost:1/unreachable",
                        "postgres.user" to "unreachable",
                        "postgres.password" to "unreachable",
                    )
                }
                application { connectDatabase(environment.config.databaseSettings()) }
                startApplication()
            }
        }
        assertContains(
            charSequence = error.message.orEmpty(),
            other = "Cannot reach PostgreSQL at jdbc:postgresql://localhost:1",
        )
    }
}
