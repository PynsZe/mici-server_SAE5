package fr.univnantes.iut.info.mici.server.catalog.api

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import fr.univnantes.iut.info.mici.server.catalog.application.DownloadCatalogFile
import fr.univnantes.iut.info.mici.server.catalog.application.GetCatalogManifest
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileDraft
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileName
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileRepository
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.catalogFile
import fr.univnantes.iut.info.mici.server.plugins.configureMonitoring
import fr.univnantes.iut.info.mici.server.plugins.configureSerialization
import fr.univnantes.iut.info.mici.server.plugins.configureStatusPages
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.io.TempDir
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CatalogRoutesTest {

    @TempDir
    lateinit var directory: Path

    // The route mounted as in plugins/Routing.kt, with the plugins it needs, on files the test can change
    private fun withManifest(files: FakeCatalogFiles, block: suspend (HttpClient) -> Unit) = testApplication {
        application {
            configureMonitoring()
            configureSerialization()
            configureStatusPages()
            routing { catalogManifestRoute(getCatalogManifest = GetCatalogManifest(files)) }
        }
        startApplication()
        block(client)
    }

    // The file route mounted as in plugins/Routing.kt, on files published in a temporary folder
    private fun withFileRoute(files: FakeCatalogFiles, block: suspend (HttpClient) -> Unit) = testApplication {
        application {
            configureMonitoring()
            configureStatusPages()
            routing { catalogFileRoute(downloadCatalogFile = DownloadCatalogFile(files)) }
        }
        startApplication()
        block(client)
    }

    @Test
    fun `the manifest lists the published files`() =
        withManifest(FakeCatalogFiles(catalogFile(version = 42))) { client ->
            val response = client.get(MANIFEST)

            assertEquals(expected = HttpStatusCode.OK, actual = response.status)
            assertEquals(
                expected = Json.parseToJsonElement(EXPECTED_MANIFEST),
                actual = Json.parseToJsonElement(response.bodyAsText()),
            )
            assertEquals(expected = "no-cache", actual = response.headers[HttpHeaders.CacheControl])
            assertEquals(expected = "\"42-2026-11-20-aaaaaaaa\"", actual = response.headers[HttpHeaders.ETag])
        }

    @Test
    fun `answers 304 without a body when the phone is up to date`() =
        withManifest(FakeCatalogFiles(catalogFile(version = 42))) { client ->
            val etag = assertNotNull(client.get(MANIFEST).headers[HttpHeaders.ETag])

            val response = client.get(MANIFEST) { header(key = HttpHeaders.IfNoneMatch, value = etag) }

            assertEquals(expected = HttpStatusCode.NotModified, actual = response.status)
            assertEquals(expected = "", actual = response.bodyAsText())
            assertEquals(expected = etag, actual = response.headers[HttpHeaders.ETag])
            assertEquals(expected = "no-cache", actual = response.headers[HttpHeaders.CacheControl])
        }

    @Test
    fun `answers 200 with the same version when only the source date changed`() {
        val files = FakeCatalogFiles(catalogFile(version = 42))
        withManifest(files) { client ->
            val etag = assertNotNull(client.get(MANIFEST).headers[HttpHeaders.ETag])
            files.versions = listOf(catalogFile(version = 42, sourceUpdatedOn = LocalDate.of(2026, 12, 1)))

            val response = client.get(MANIFEST) { header(key = HttpHeaders.IfNoneMatch, value = etag) }

            assertEquals(expected = HttpStatusCode.OK, actual = response.status)
            val file = Json
                .parseToJsonElement(response.bodyAsText())
                .jsonObject
                .getValue("files")
                .jsonArray
                .single()
            assertEquals(
                expected = 42,
                actual = file.jsonObject
                    .getValue("version")
                    .jsonPrimitive.int,
            )
            assertEquals(
                expected = "2026-12-01",
                actual = file.jsonObject
                    .getValue("sourceUpdatedOn")
                    .jsonPrimitive.content,
            )
        }
    }

    @Test
    fun `answers 503 before the first file is generated`() = withManifest(FakeCatalogFiles()) { client ->
        assertEquals(expected = HttpStatusCode.ServiceUnavailable, actual = client.get(MANIFEST).status)
    }

    @Test
    fun `writes no log line`() {
        val rootLogger = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as Logger
        val logs = ListAppender<ILoggingEvent>().apply { start() }
        val files = FakeCatalogFiles(catalogFile(version = 42))
        try {
            withManifest(files) { client ->
                // Only the requests: not the lines of the start of the application
                rootLogger.addAppender(logs)
                val etag = client.get(MANIFEST).headers[HttpHeaders.ETag].orEmpty()
                client.get(MANIFEST) { header(key = HttpHeaders.IfNoneMatch, value = etag) }
                files.versions = emptyList()
                client.get(MANIFEST)
                rootLogger.detachAppender(logs)
            }
        } finally {
            rootLogger.detachAppender(logs)
        }

        // Ktor writes this line in the background when the test server starts, sometimes after the first request
        val requestLogs = logs.list.filterNot { it.formattedMessage.startsWith("Responding at ") }
        assertTrue(requestLogs.isEmpty(), "Log lines: ${requestLogs.map { it.loggerName to it.formattedMessage }}")
    }

    @Test
    fun `sends a published file with its headers`() {
        val content = byteArrayOf(0x1f, 0x8b.toByte(), 1, 2, 3)
        Files.write(directory.resolve("catalog-42-aaaaaaaa.db.gz"), content)

        withFileRoute(FakeCatalogFiles(catalogFile(version = 42), directory = directory)) { client ->
            val response = client.get("$FILES/catalog-42-aaaaaaaa.db.gz")

            assertEquals(expected = HttpStatusCode.OK, actual = response.status)
            assertContentEquals(expected = content, actual = response.bodyAsBytes())
            assertEquals(expected = "application/gzip", actual = response.headers[HttpHeaders.ContentType])
            assertEquals(
                expected = "public, max-age=31536000, immutable",
                actual = response.headers[HttpHeaders.CacheControl],
            )
        }
    }

    @Test
    fun `answers 404 for any name that is not a published file`() {
        Files.write(directory.resolve("catalog-42-aaaaaaaa.db.gz"), byteArrayOf(1))
        Files.write(directory.resolve(".env"), byteArrayOf(1))

        withFileRoute(FakeCatalogFiles(catalogFile(version = 42), directory = directory)) { client ->
            // A version no longer kept, without its sha256 or with another one, an unknown name, then attempts to leave
            // the folder of the files
            listOf(
                "catalog-39-aaaaaaaa.db.gz",
                "catalog-42.db.gz",
                "catalog-42-bbbbbbbb.db.gz",
                "unknown.db.gz",
                "../.env",
                "catalog-42-aaaaaaaa.db.gz/..",
                "%2e%2e%2f.env",
            ).forEach { name ->
                assertEquals(
                    expected = HttpStatusCode.NotFound,
                    actual = client.get("$FILES/$name").status,
                    message = "for $name",
                )
            }
        }
    }

    // Only what the routes read: the published versions, all on the disk, in [directory]
    private class FakeCatalogFiles(vararg versions: CatalogFile, private val directory: Path = Path.of("")) :
        CatalogFileRepository {
        var versions: List<CatalogFile> = versions.toList()

        override suspend fun published(name: CatalogFileName) =
            versions.filter { it.name == name }.sortedByDescending { it.version.value }

        override suspend fun isAvailable(file: CatalogFile) = true

        override fun pathOf(file: CatalogFile): Path = directory.resolve(file.fileName)

        override suspend fun publish(draft: CatalogFileDraft): CatalogFile = error("Not used by the routes")

        override suspend fun remove(file: CatalogFile): Unit = error("Not used by the routes")

        override suspend fun updateSourceDate(file: CatalogFile, sourceUpdatedOn: LocalDate?): Unit =
            error("Not used by the routes")
    }

    private companion object {
        const val MANIFEST = "/catalog/v1/manifest"
        const val FILES = "/catalog/v1/files"
        val EXPECTED_MANIFEST = """
            {
              "format": 1,
              "files": [
                {
                  "name": "catalog",
                  "version": 42,
                  "sourceUpdatedOn": "2026-11-20",
                  "path": "/catalog/v1/files/catalog-42-aaaaaaaa.db.gz",
                  "sizeBytes": 1260000,
                  "sha256": "${"a".repeat(64)}"
                }
              ]
            }
        """.trimIndent()
    }
}
