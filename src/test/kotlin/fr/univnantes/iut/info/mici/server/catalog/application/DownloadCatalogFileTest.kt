package fr.univnantes.iut.info.mici.server.catalog.application

import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileDraft
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileName
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileRepository
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.catalogFile
import kotlinx.coroutines.runBlocking
import java.nio.file.Path
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DownloadCatalogFileTest {

    private val files = PublishedFiles()

    private fun download(fileName: String): Path? = runBlocking { DownloadCatalogFile(files)(fileName) }

    @Test
    fun `gives the place of a kept version`() {
        files.versions += listOf(catalogFile(version = 41), catalogFile(version = 42))

        assertEquals(
            expected = Path.of("published", "catalog-41-aaaaaaaa.db.gz"),
            actual = download("catalog-41-aaaaaaaa.db.gz"),
        )
    }

    @Test
    fun `finds nothing for a version no longer kept`() {
        files.versions += catalogFile(version = 42)

        assertNull(download("catalog-39-aaaaaaaa.db.gz"))
    }

    @Test
    fun `finds nothing for a version whose file is no longer on the disk`() {
        files.versions += catalogFile(version = 42)
        files.missing += catalogFile(version = 42)

        assertNull(download("catalog-42-aaaaaaaa.db.gz"))
    }

    @Test
    fun `finds nothing for a name that is not a published file`() {
        files.versions += catalogFile(version = 42)

        listOf("unknown.db.gz", "../.env", "catalog-42-aaaaaaaa.db.gz/..", "./catalog-42-aaaaaaaa.db.gz", "")
            .forEach { name -> assertNull(download(name), "for \"$name\"") }
    }

    @Test
    fun `finds nothing for a published version without its sha256 or with another one`() {
        files.versions += catalogFile(version = 42)

        listOf("catalog-42.db.gz", "catalog-42-bbbbbbbb.db.gz").forEach { name ->
            assertNull(download(name), "for \"$name\"")
        }
    }

    // Only what the download reads: the published versions, whether their file is on the disk, and its place
    private class PublishedFiles : CatalogFileRepository {
        val versions = mutableListOf<CatalogFile>()
        val missing = mutableListOf<CatalogFile>()

        override suspend fun published(name: CatalogFileName) =
            versions.filter { it.name == name }.sortedByDescending { it.version.value }

        override suspend fun isAvailable(file: CatalogFile) = file !in missing

        override fun pathOf(file: CatalogFile): Path = Path.of("published", file.fileName)

        override suspend fun publish(draft: CatalogFileDraft): CatalogFile = error("Not used by the download")

        override suspend fun remove(file: CatalogFile): Unit = error("Not used by the download")

        override suspend fun updateSourceDate(file: CatalogFile, sourceUpdatedOn: LocalDate?): Unit =
            error("Not used by the download")
    }
}
