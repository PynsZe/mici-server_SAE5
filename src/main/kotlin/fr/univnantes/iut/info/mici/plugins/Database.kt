package fr.univnantes.iut.info.mici.plugins

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import com.zaxxer.hikari.pool.HikariPool.PoolInitializationException
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.config.ApplicationConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.v1.jdbc.Database
import java.sql.DriverManager
import java.util.Properties

// Where the database is, read from application.yaml
data class DatabaseSettings(val url: String, val user: String, val password: String) {
    // Keeps the password out of the logs
    override fun toString() = "DatabaseSettings(url=$url, user=$user, password=***)"
}

fun ApplicationConfig.databaseSettings() = DatabaseSettings(
    url = property("postgres.url").getString(),
    user = property("postgres.user").getString(),
    password = property("postgres.password").getString(),
)

// The database of the server: the pool for the repositories, its own short connections for /_health
class AppDatabase(val exposed: Database, private val settings: DatabaseSettings) {
    // The driver bounds the connection and the query: a frozen database cannot block /_health for long
    suspend fun isReachable(dispatcher: CoroutineDispatcher = Dispatchers.IO): Boolean = withContext(dispatcher) {
        val properties = Properties().apply {
            setProperty("user", settings.user)
            setProperty("password", settings.password)
            setProperty("loginTimeout", HEALTH_CHECK_STEP_SECONDS)
            setProperty("socketTimeout", HEALTH_CHECK_STEP_SECONDS)
        }
        runCatching {
            DriverManager.getConnection(settings.url, properties).use { connection ->
                connection.createStatement().use { it.execute("SELECT 1") }
            }
        }.isSuccess
    }
}

fun Application.connectDatabase(settings: DatabaseSettings): AppDatabase {
    val dataSource = try {
        // Open for the whole life of the application, closed when it stops
        @Suppress("MissingUseCall")
        HikariDataSource(
            HikariConfig().apply {
                jdbcUrl = settings.url
                username = settings.user
                password = settings.password
                // Fails at startup when the first connection cannot be opened
                initializationFailTimeout = 1
            },
        )
    } catch (exception: PoolInitializationException) {
        throw IllegalStateException(
            "Cannot reach PostgreSQL at ${settings.url} (${exception.cause?.message ?: exception.message}). " +
                "Is it started? docker compose up -d",
            exception,
        )
    }
    monitor.subscribe(ApplicationStopped) { dataSource.close() }
    Flyway.configure()
        .dataSource(dataSource)
        .locations("classpath:db/migration")
        .cleanDisabled(true)
        .load()
        .migrate()
    return AppDatabase(exposed = Database.connect(dataSource), settings = settings)
}

// Connection, then query: 2 seconds at most for /_health
private const val HEALTH_CHECK_STEP_SECONDS = "1"
