package fr.univnantes.iut.info.mici.server.catalog.api

import fr.univnantes.iut.info.mici.server.catalog.application.GetCatalogManifest
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileDraft
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileName
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileRepository
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.catalogFile
import fr.univnantes.iut.info.mici.server.plugins.configureSerialization
import fr.univnantes.iut.info.mici.server.plugins.configureStatusPages
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class CatalogRoutesTest {

    @Test
    fun `the manifest lists the published files`() = testApplication {
        val files = FakeCatalogFiles(catalogFile(version = 42))
        application {
            configureSerialization()
            configureStatusPages()
            routing { catalogManifestRoute(getCatalogManifest = GetCatalogManifest(files)) }
        }

        val response = client.get("/catalog/v1/manifest")

        assertEquals(expected = HttpStatusCode.OK, actual = response.status)
        assertEquals(
            expected = Json.parseToJsonElement(EXPECTED_MANIFEST),
            actual = Json.parseToJsonElement(response.bodyAsText()),
        )
        assertEquals(expected = "no-cache", actual = response.headers[HttpHeaders.CacheControl])
    }

    // Only what the manifest reads: the published versions, all on the disk
    private class FakeCatalogFiles(private vararg val versions: CatalogFile) : CatalogFileRepository {
        override suspend fun published(name: CatalogFileName) =
            versions.filter { it.name == name }.sortedByDescending { it.version.value }

        override suspend fun isAvailable(file: CatalogFile) = true

        override suspend fun publish(draft: CatalogFileDraft): CatalogFile = error("Not used by the manifest")

        override suspend fun remove(file: CatalogFile): Unit = error("Not used by the manifest")

        override suspend fun updateSourceDate(file: CatalogFile, sourceUpdatedOn: LocalDate?): Unit =
            error("Not used by the manifest")
    }

    private companion object {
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
