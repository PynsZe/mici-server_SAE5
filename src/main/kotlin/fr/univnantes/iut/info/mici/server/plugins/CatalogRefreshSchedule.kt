package fr.univnantes.iut.info.mici.server.plugins

import fr.univnantes.iut.info.mici.server.catalog.application.ImportCatalog
import fr.univnantes.iut.info.mici.server.catalog.application.RefreshCatalog
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.CatalogRefresh
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.ExposedCatalogImportRepository
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm.BdpmSourceFetcher
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.config.ApplicationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private val logger = LoggerFactory.getLogger("CatalogRefresh")

// The BDPM changes once or twice a month: more often would only load the site
private val MIN_INTERVAL = 1.hours

/**
 * Settings of the automatic refresh of the catalog.
 *
 * @property interval time between two refreshes, at least one hour.
 * @throws IllegalArgumentException if [interval] is shorter than one hour.
 */
data class CatalogRefreshSettings(val interval: Duration) {
    init {
        require(interval >= MIN_INTERVAL) { "catalogRefresh.interval must be at least $MIN_INTERVAL: $interval" }
    }
}

/**
 * Reads the catalogRefresh section of the configuration: enabled, then interval, written like `24h` or `1d`.
 *
 * @return the settings, or null when the refresh is off: enabled is false, or missing as in the tests.
 * @throws IllegalArgumentException if interval cannot be read or is shorter than one hour.
 */
fun ApplicationConfig.catalogRefreshSettings(): CatalogRefreshSettings? {
    val isEnabled = propertyOrNull("catalogRefresh.enabled")?.run { getString().toBooleanStrict() }
    if (isEnabled != true) return null
    return CatalogRefreshSettings(interval = Duration.parse(property("catalogRefresh.interval").getString()))
}

/**
 * Imports the BDPM without a member of the team: once at startup, then after each interval, only when it changed. Each
 * refresh then generates the files the phone downloads, into [filesDirectory]. The HTTP client and the refreshes stop
 * with the application.
 */
fun Application.scheduleCatalogRefresh(database: AppDatabase, settings: CatalogRefreshSettings, filesDirectory: Path) {
    // Open for the whole life of the application, closed when it stops
    @Suppress("MissingUseCall")
    val client = HttpClient(CIO) {
        install(HttpTimeout) {
            connectTimeoutMillis = 30.seconds.inWholeMilliseconds
            socketTimeoutMillis = 1.minutes.inWholeMilliseconds
            requestTimeoutMillis = 5.minutes.inWholeMilliseconds
        }
        install(UserAgent) { agent = "mici-server" }
    }
    monitor.subscribe(ApplicationStopped) { client.close() }
    val repository = ExposedCatalogImportRepository(database.exposed)
    val refreshCatalog = RefreshCatalog(
        fetcher = BdpmSourceFetcher(client = client),
        catalogImport = repository,
        importCatalog = ImportCatalog(repository),
        generateCatalogFiles = generateCatalogFiles(database = database.exposed, directory = filesDirectory),
    )
    logger.info("Catalog refresh every {}", settings.interval)
    launch { refreshEvery(interval = settings.interval, refresh = refreshCatalog::invoke) }
}

/**
 * Runs [refresh] at once, then after each [interval], until the coroutine is cancelled. A failed refresh is logged and
 * the next one runs as planned.
 */
internal suspend fun refreshEvery(interval: Duration, refresh: suspend () -> CatalogRefresh) {
    while (true) {
        refreshOnce(refresh)
        delay(interval)
    }
}

// Every error is logged, so that the next refreshes still run: catching them all is on purpose
@Suppress("TooGenericExceptionCaught")
private suspend fun refreshOnce(refresh: suspend () -> CatalogRefresh) {
    try {
        val result = refresh()
        when (result) {
            is CatalogRefresh.Unchanged -> logger.info("BDPM unchanged since the last import: nothing imported")
            is CatalogRefresh.Imported -> logger.info("Catalog imported from the BDPM: {}", result.summary)
        }
        logger.logPublishedFiles(result.publishedFiles)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error("Catalog refresh failed, the published files are unchanged: {}", e.message, e)
    }
}
