package fr.univnantes.iut.info.mici.server.plugins

import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.CatalogRefresh
import io.ktor.server.config.MapApplicationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

class CatalogRefreshScheduleTest {

    @Test
    fun `the refresh is off when the configuration does not mention it, as in the tests`() {
        assertNull(MapApplicationConfig().catalogRefreshSettings())
    }

    @Test
    fun `the refresh is off when it is disabled`() {
        assertNull(config(enabled = "false", interval = "24h").catalogRefreshSettings())
    }

    @Test
    fun `reads the interval of the refresh`() {
        assertEquals(
            expected = CatalogRefreshSettings(interval = 1.days),
            actual = config(enabled = "true", interval = "1d").catalogRefreshSettings(),
        )
    }

    @Test
    fun `refuses an interval shorter than one hour or unreadable`() {
        listOf("30m", "0s", "tomorrow").forEach { interval ->
            assertFailsWith<IllegalArgumentException>(message = interval) {
                config(enabled = "true", interval = interval).catalogRefreshSettings()
            }
        }
    }

    @Test
    fun `accepts an interval of exactly one hour`() {
        assertEquals(expected = 1.hours, actual = CatalogRefreshSettings(interval = 60.minutes).interval)
    }

    @Test
    fun `refreshes again after a failed refresh`() {
        val results = mutableListOf<String>()

        assertFailsWith<CancellationException> {
            runBlocking {
                refreshEvery(interval = 1.milliseconds) {
                    results += "refresh ${results.size + 1}"
                    when (results.size) {
                        1 -> error("BDPM site unreachable")

                        2 -> CatalogRefresh.Unchanged(publishedFiles = emptyList())

                        // Ends the loop as the server does when it stops
                        else -> throw CancellationException("server stopped")
                    }
                }
            }
        }

        assertEquals(expected = listOf("refresh 1", "refresh 2", "refresh 3"), actual = results)
    }

    private fun config(enabled: String, interval: String) = MapApplicationConfig(
        "catalogRefresh.enabled" to enabled,
        "catalogRefresh.interval" to interval,
    )
}
