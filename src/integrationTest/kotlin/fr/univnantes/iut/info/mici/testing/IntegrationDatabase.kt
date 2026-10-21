package fr.univnantes.iut.info.mici.testing

import io.ktor.server.config.MapApplicationConfig
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.v1.jdbc.Database
import java.sql.DriverManager

object IntegrationDatabase {
    private val url = System.getenv("TEST_DB_URL") ?: "jdbc:postgresql://localhost:5433/mici_test"
    private val user = System.getenv("TEST_DB_USER") ?: "mici_test"
    private val password = System.getenv("TEST_DB_PASSWORD") ?: "mici_test"

    val config get() = MapApplicationConfig(
        "postgres.url" to url,
        "postgres.user" to user,
        "postgres.password" to password,
    )

    // Clean is allowed only here, on the throwaway database of the tests
    fun flyway(): Flyway = Flyway.configure()
        .dataSource(url, user, password)
        .locations("classpath:db/migration")
        .cleanDisabled(false)
        .load()

    fun connect(): Database =
        Database.connect(url = url, driver = "org.postgresql.Driver", user = user, password = password)

    fun reset() {
        runCatching { DriverManager.getConnection(url, user, password).close() }.onFailure { error ->
            throw IllegalStateException(
                "Cannot reach the test database at $url (${error.message.orEmpty()}). " +
                    "Is postgres-test started? docker compose up -d postgres-test",
                error,
            )
        }
        flyway().run {
            clean()
            migrate()
        }
    }
}
