package fr.univnantes.iut.info.mici.server.testing

import fr.univnantes.iut.info.mici.server.shared.infrastructure.query
import io.ktor.server.config.MapApplicationConfig
import kotlinx.coroutines.runBlocking
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import kotlin.io.path.createTempDirectory
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

object IntegrationDatabase {
    private val catalogFilesDirectory by lazy { createTempDirectory("mici-catalog-files") }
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

    // Shared by the tests that need a Database, such as the repositories
    val database: Database by lazy { connect() }

    // Set once the schema is migrated: truncateTables() then only empties the tables
    private var isMigrated = false

    val config get() = MapApplicationConfig(
        "postgres.url" to url,
        "postgres.user" to user,
        "postgres.password" to password,
        // The tests never download the BDPM
        "catalogRefresh.enabled" to "false",
        // Read by module() for the manifest route: never the catalog-files folder of the developer
        "catalogFiles.directory" to catalogFilesDirectory.toString(),
    )

    // Clean is allowed only here, on the throwaway database of the tests
    fun flyway(): Flyway = Flyway
        .configure()
        .dataSource(url, user, password)
        .schemas(schema)
        .locations("classpath:db/migration")
        .cleanDisabled(false)
        .load()

    // A plain JDBC connection, outside Exposed: for a test that holds a lock while the code under test runs
    fun jdbcConnection(): Connection = DriverManager.getConnection(url, user, password)

    fun connect(): Database =
        Database.connect(url = url, driver = "org.postgresql.Driver", user = user, password = password)

    // Replays every migration on an empty schema: for the tests of the migrations themselves
    fun reset() {
        reachable.getOrThrow()
        flyway().run {
            clean()
            migrate()
        }
        isMigrated = true
    }

    // Empties the tables the tests fill and restarts their sequences, migrating only on the first call: much faster
    // than reset(). The rows written by the migrations themselves (atc_class) are kept.
    fun truncateTables() {
        if (!isMigrated) reset()
        transaction {
            val tables = exec(
                "SELECT tablename FROM pg_tables " +
                    "WHERE schemaname = current_schema() AND tablename NOT IN ('flyway_schema_history', 'atc_class')",
            ) { resultSet -> generateSequence { resultSet.takeIf { it.next() }?.getString("tablename") }.toList() }
            if (!tables.isNullOrEmpty()) exec("TRUNCATE TABLE ${tables.joinToString()} RESTART IDENTITY")
        }
    }

    fun <T> transaction(block: JdbcTransaction.() -> T): T = runBlocking { database.query(block = block) }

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
