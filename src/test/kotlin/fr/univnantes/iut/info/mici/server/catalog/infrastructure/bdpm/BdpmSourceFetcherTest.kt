package fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm

import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSource
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Downloads from a fake BDPM site that serves the samples of src/test/resources/bdpm. */
class BdpmSourceFetcherTest {

    private val samples = Path.of(requireNotNull(javaClass.getResource("/bdpm")).toURI())
    private val requested = mutableListOf<String>()

    @Test
    fun `gives the date of the banner and the six downloaded files`(@TempDir parent: Path) {
        val (updatedOn, fingerprint) = withFetcher(parent = parent) { fetcher ->
            fetcher.withSource { source -> source.updatedOn() to source.fingerprint() }
        }

        assertEquals(expected = LocalDate.of(2026, 11, 30), actual = updatedOn)
        assertEquals(
            expected = BdpmCatalogueSource(directory = samples, updatedOn = null).fingerprint(),
            actual = fingerprint,
        )
        assertEquals(
            expected = listOf("/telechargement") + BdpmFileNames.ALL.map { "/download/file/$it" },
            actual = requested,
        )
    }

    @Test
    fun `gives a source that reads every downloaded file`(@TempDir parent: Path) {
        val counts = withFetcher(parent = parent) { fetcher -> fetcher.withSource(::countLines) }

        assertEquals(expected = countLines(BdpmCatalogueSource(directory = samples, updatedOn = null)), actual = counts)
    }

    @Test
    fun `deletes the downloaded files once the block is done`(@TempDir parent: Path) {
        withFetcher(parent = parent) { fetcher -> fetcher.withSource { source -> source.products().count() } }

        assertNothingLeftIn(parent)
    }

    @Test
    fun `deletes the downloaded files and throws the error of the block when it fails`(@TempDir parent: Path) {
        val blockError = IllegalStateException("import refused")

        val thrown = assertFailsWith<IllegalStateException> {
            withFetcher(parent = parent) { fetcher -> fetcher.withSource { throw blockError } }
        }

        assertSame(expected = blockError, actual = thrown)
        assertNothingLeftIn(parent)
    }

    @Test
    fun `does not call the block when a file cannot be downloaded`(@TempDir parent: Path) {
        var isBlockCalled = false

        val error = assertFailsWith<IllegalStateException> {
            withFetcher(parent = parent, missingFile = BdpmFileNames.COMPOSITIONS) { fetcher ->
                fetcher.withSource { isBlockCalled = true }
            }
        }

        assertEquals(
            expected = "Download of $SITE/download/file/${BdpmFileNames.COMPOSITIONS} failed: HTTP 404 Not Found",
            actual = error.message,
        )
        assertEquals(expected = false, actual = isBlockCalled)
        assertNothingLeftIn(parent)
    }

    @Test
    fun `does not call the block when a file is empty, so that an import never erases its data`(@TempDir parent: Path) {
        var isBlockCalled = false

        val error = assertFailsWith<IllegalStateException> {
            withFetcher(parent = parent, emptyFile = BdpmFileNames.PRESENTATIONS) { fetcher ->
                fetcher.withSource { isBlockCalled = true }
            }
        }

        assertEquals(
            expected = "Download of $SITE/download/file/${BdpmFileNames.PRESENTATIONS} returned an empty file",
            actual = error.message,
        )
        assertEquals(expected = false, actual = isBlockCalled)
        assertNothingLeftIn(parent)
    }

    @Test
    fun `downloads no file when the page has no date`(@TempDir parent: Path) {
        var isBlockCalled = false

        assertFailsWith<IllegalStateException> {
            withFetcher(parent = parent, page = "<p>Maintenance</p>") { fetcher ->
                fetcher.withSource { isBlockCalled = true }
            }
        }

        assertEquals(expected = listOf("/telechargement"), actual = requested)
        assertEquals(expected = false, actual = isBlockCalled)
        assertNothingLeftIn(parent)
    }

    // Runs [block] with a fetcher that downloads from the fake site, then closes its client
    private fun <T> withFetcher(
        parent: Path,
        page: String = PAGE,
        missingFile: String? = null,
        emptyFile: String? = null,
        block: suspend (BdpmSourceFetcher) -> T,
    ): T = MockEngine { request ->
        val path = request.url.encodedPath
        requested += path
        val name = path.substringAfterLast('/')
        when {
            path == "/telechargement" -> respond(content = page, headers = HTML)
            name == missingFile -> respondError(status = HttpStatusCode.NotFound)
            name == emptyFile -> respond(content = ByteArray(0))
            else -> respond(content = Files.readAllBytes(samples.resolve(name)))
        }
    }.use { engine ->
        HttpClient(engine).use { client ->
            runBlocking { block(BdpmSourceFetcher(client = client, siteUrl = SITE, temporaryParent = parent)) }
        }
    }

    // Lines read from each file of [source], in the order of BdpmFileNames.ALL
    private fun countLines(source: CatalogueSource): List<Int> = listOf(
        source.products().count(),
        source.presentations().count(),
        source.compositions().count(),
        source.genericGroupMembers().count(),
        source.productAtcCodes().count(),
        source.dispensingConditions().count(),
    )

    private fun assertNothingLeftIn(parent: Path) {
        Files.list(parent).use { files -> assertTrue(files.toList().isEmpty(), "files left in $parent") }
    }

    private companion object {
        const val SITE = "https://bdpm.test"
        const val PAGE = "<p>\n  Dernière mise à jour le 30/11/2026\n</p>"
        val HTML = headersOf(name = HttpHeaders.ContentType, value = "text/html; charset=UTF-8")
    }
}
