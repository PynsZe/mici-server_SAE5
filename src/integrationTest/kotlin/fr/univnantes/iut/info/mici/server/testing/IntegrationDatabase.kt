package fr.univnantes.iut.info.mici.server.testing

import io.ktor.server.config.MapApplicationConfig
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.v1.jdbc.Database
import java.sql.DriverManager
import java.sql.SQLException
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

object IntegrationDatabase {
    private val schema = "test_${ProcessHandle.current().pid()}"
    private val baseUrl = System.getenv("TEST_DB_URL") ?: "jdbc:postgresql://localhost:5433/mici_test"
    private val url = "$baseUrl?currentSchema=$schema"
    private val user = System.getenv("TEST_DB_USER") ?: "mici_test"
    private val password = System.getenv("TEST_DB_PASSWORD") ?: "mici_test"

    // In CI, PostgreSQL can take 80 s to start while GitLab only waits 30 s; locally, a stopped database fails fast
    private val startupWait = if (System.getenv("CI") != null) 60.seconds else 3.seconds
    private val retryDelay = 1.seconds

    // Waited for once per test run: the result, success or failure, is kept for the following tests
    private val reachable: Result<Unit> by lazy { runCatching { awaitDatabase() } }

    val config get() = MapApplicationConfig(
        "postgres.url" to url,
        "postgres.user" to user,
        "postgres.password" to password,
    )

    // Clean is allowed only here, on the throwaway database of the tests
    fun flyway(): Flyway = Flyway
        .configure()
        .dataSource(url, user, password)
        .schemas(schema)
        .locations("classpath:db/migration")
        .cleanDisabled(false)
        .load()

    fun connect(): Database =
        Database.connect(url = url, driver = "org.postgresql.Driver", user = user, password = password)

    fun reset() {
        reachable.getOrThrow()
        flyway().run {
            clean()
            migrate()
        }
    }

    private fun awaitDatabase() {
        val deadline = TimeSource.Monotonic.markNow() + startupWait
        var lastError: SQLException? = null
        while (deadline.hasNotPassedNow()) {
            try {
                DriverManager.getConnection(url, user, password).close()
                return
            } catch (error: SQLException) {
                lastError = error
                Thread.sleep(retryDelay.inWholeMilliseconds)
            }
        }
        throw IllegalStateException(
            "Cannot reach the test database at $url (${lastError?.message.orEmpty()}). " +
                "Is postgres-test started? docker compose up -d postgres-test",
            lastError,
        )
    }
}
