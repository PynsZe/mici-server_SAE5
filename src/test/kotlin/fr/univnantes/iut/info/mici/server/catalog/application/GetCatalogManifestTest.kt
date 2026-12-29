package fr.univnantes.iut.info.mici.server.catalog.application

import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileDraft
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileName
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileRepository
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogManifest
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.catalogFile
import kotlinx.coroutines.runBlocking
import java.nio.file.Path
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GetCatalogManifestTest {

    private val files = PublishedFiles()

    @Test
    fun `lists the most recent version of each file`() {
        files.versions += listOf(catalogFile(version = 41), catalogFile(version = 42))

        val manifest = runBlocking { GetCatalogManifest(files)() }

        assertEquals(expected = CatalogManifest(listOf(catalogFile(version = 42))), actual = manifest)
    }

    @Test
    fun `skips a version whose file is no longer on the disk`() {
        files.versions += listOf(catalogFile(version = 41), catalogFile(version = 42))
        files.missing += catalogFile(version = 42)

        val manifest = runBlocking { GetCatalogManifest(files)() }

        assertEquals(expected = CatalogManifest(listOf(catalogFile(version = 41))), actual = manifest)
    }

    @Test
    fun `has no manifest before the first file is published`() {
        assertNull(runBlocking { GetCatalogManifest(files)() })
    }

    @Test
    fun `has no manifest when no published file is on the disk`() {
        files.versions += catalogFile(version = 42)
        files.missing += catalogFile(version = 42)

        assertNull(runBlocking { GetCatalogManifest(files)() })
    }

    // Only what the manifest reads: the published versions and whether their file is on the disk
    private class PublishedFiles : CatalogFileRepository {
        val versions = mutableListOf<CatalogFile>()
        val missing = mutableListOf<CatalogFile>()

        override suspend fun published(name: CatalogFileName) =
            versions.filter { it.name == name }.sortedByDescending { it.version.value }

        override suspend fun isAvailable(file: CatalogFile) = file !in missing

        override fun pathOf(file: CatalogFile): Path = Path.of(file.fileName)

        override suspend fun publish(draft: CatalogFileDraft): CatalogFile = error("Not used by the manifest")

        override suspend fun remove(file: CatalogFile): Unit = error("Not used by the manifest")

        override suspend fun updateSourceDate(file: CatalogFile, sourceUpdatedOn: LocalDate?): Unit =
            error("Not used by the manifest")
    }
}
