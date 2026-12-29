package fr.univnantes.iut.info.mici.server.catalog.api

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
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
import org.slf4j.LoggerFactory
import java.nio.file.Path
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CatalogRoutesTest {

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
            assertEquals(expected = "\"42-2026-11-20\"", actual = response.headers[HttpHeaders.ETag])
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

        assertTrue(logs.list.isEmpty(), "Log lines: ${logs.list.map { it.loggerName to it.formattedMessage }}")
    }

    // Only what the manifest reads: the published versions, all on the disk
    private class FakeCatalogFiles(vararg versions: CatalogFile) : CatalogFileRepository {
        var versions: List<CatalogFile> = versions.toList()

        override suspend fun published(name: CatalogFileName) =
            versions.filter { it.name == name }.sortedByDescending { it.version.value }

        override suspend fun isAvailable(file: CatalogFile) = true

        override fun pathOf(file: CatalogFile): Path = Path.of(file.fileName)

        override suspend fun publish(draft: CatalogFileDraft): CatalogFile = error("Not used by the manifest")

        override suspend fun remove(file: CatalogFile): Unit = error("Not used by the manifest")

        override suspend fun updateSourceDate(file: CatalogFile, sourceUpdatedOn: LocalDate?): Unit =
            error("Not used by the manifest")
    }

    private companion object {
        const val MANIFEST = "/catalog/v1/manifest"
        val EXPECTED_MANIFEST = """
            {
              "format": 1,
              "files": [
                {
                  "name": "catalog",
                  "version": 42,
                  "sourceUpdatedOn": "2026-11-20",
                  "path": "/catalog/v1/files/catalog-42.db.gz",
                  "sizeBytes": 1260000,
                  "sha256": "${"a".repeat(64)}"
                }
              ]
            }
        """.trimIndent()
    }
}
