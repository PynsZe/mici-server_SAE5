package fr.univnantes.iut.info.mici.server.catalog.application

import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportId
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileBuilder
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileDraft
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileName
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileRepository
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.Sha256
import kotlinx.coroutines.runBlocking
import java.nio.file.Path
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GenerateCatalogFilesTest {

    private val files = InMemoryCatalogFiles()

    @Test
    fun `publishes the first file`() {
        val builder = FakeBuilder(file(version = 1))

        val published = runBlocking { GenerateCatalogFiles(builder, files)() }

        assertEquals(expected = listOf(file(version = 1)), actual = published)
        assertEquals(expected = listOf(file(version = 1)), actual = files.versions)
        assertEquals(expected = listOf(PATH), actual = builder.discarded)
    }

    @Test
    fun `publishes nothing before the first successful import`() {
        val published = runBlocking { GenerateCatalogFiles(FakeBuilder(file = null), files)() }

        assertEquals(expected = emptyList(), actual = published)
        assertEquals(expected = emptyList(), actual = files.versions)
    }

    @Test
    fun `an unchanged content creates no version and the built file is deleted`() {
        files.versions.add(file(version = 1))
        val builder = FakeBuilder(file(version = 2))

        val published = runBlocking { GenerateCatalogFiles(builder, files)() }

        assertEquals(expected = emptyList(), actual = published)
        assertEquals(expected = listOf(file(version = 1)), actual = files.versions)
        assertEquals(expected = listOf(PATH), actual = builder.discarded)
    }

    @Test
    fun `a missing file is published again under the same version`() {
        files.versions.add(file(version = 1))
        files.missing.add(file(version = 1))
        val builder = FakeBuilder(file(version = 1))

        val published = runBlocking { GenerateCatalogFiles(builder, files)() }

        assertEquals(expected = listOf(file(version = 1)), actual = published)
        assertEquals(expected = listOf(file(version = 1)), actual = files.versions)
        assertEquals(expected = emptyList(), actual = files.removed)
        assertEquals(expected = listOf(PATH), actual = builder.discarded)
    }

    @Test
    fun `a missing file is replaced by the new version of an unchanged import`() {
        files.versions.add(file(version = 1))
        files.missing.add(file(version = 1))

        val published = runBlocking { GenerateCatalogFiles(FakeBuilder(file(version = 2)), files)() }

        assertEquals(expected = listOf(file(version = 2)), actual = published)
        assertEquals(expected = listOf(file(version = 2)), actual = files.versions)
        assertEquals(expected = listOf(file(version = 1)), actual = files.removed)
    }

    @Test
    fun `a new date of the source updates the last version without creating one`() {
        files.versions.add(file(version = 1))
        val builder = FakeBuilder(file(version = 2).copy(sourceUpdatedOn = NEW_DATE))

        val published = runBlocking { GenerateCatalogFiles(builder, files)() }

        assertEquals(expected = emptyList(), actual = published)
        assertEquals(expected = listOf(file(version = 1).copy(sourceUpdatedOn = NEW_DATE)), actual = files.versions)
        assertEquals(expected = listOf(PATH), actual = builder.discarded)
    }

    @Test
    fun `compares with the most recent version only`() {
        files.versions.addAll(listOf(file(version = 1, content = 'c'), file(version = 2, content = 'd')))

        val published = runBlocking { GenerateCatalogFiles(FakeBuilder(file(version = 3, content = 'c')), files)() }

        assertEquals(expected = listOf(file(version = 3, content = 'c')), actual = published)
    }

    @Test
    fun `the 4th version deletes the 1st`() {
        files.versions.addAll(listOf(1L, 2L, 3L).map { file(version = it, content = 'c') })

        runBlocking { GenerateCatalogFiles(FakeBuilder(file(version = 4)), files)() }

        assertEquals(
            expected = listOf(4L, 3L, 2L),
            actual = runBlocking {
                files.published(CatalogFileName.CATALOG)
            }.map { it.version.value },
        )
        assertEquals(expected = listOf(1L), actual = files.removed.map { it.version.value })
    }

    @Test
    fun `a failed publication deletes the built file and keeps the published versions`() {
        files.versions.add(file(version = 1, content = 'c'))
        files.failure = IllegalStateException("disk full")
        val builder = FakeBuilder(file(version = 2))

        assertFailsWith<IllegalStateException> { runBlocking { GenerateCatalogFiles(builder, files)() } }

        assertEquals(expected = listOf(file(version = 1, content = 'c')), actual = files.versions)
        assertEquals(expected = listOf(PATH), actual = builder.discarded)
    }

    private class FakeBuilder(private val file: CatalogFile?) : CatalogFileBuilder {
        val discarded = mutableListOf<Path>()

        override suspend fun build(name: CatalogFileName) = file?.let { CatalogFileDraft(file = it, path = PATH) }

        override suspend fun discard(draft: CatalogFileDraft) {
            discarded.add(draft.path)
        }
    }

    private class InMemoryCatalogFiles : CatalogFileRepository {
        val versions = mutableListOf<CatalogFile>()
        val removed = mutableListOf<CatalogFile>()
        val missing = mutableListOf<CatalogFile>()
        var failure: Exception? = null

        override suspend fun published(name: CatalogFileName) =
            versions.filter { it.name == name }.sortedByDescending { it.version.value }

        override suspend fun publish(draft: CatalogFileDraft): CatalogFile {
            failure?.let { throw it }
            versions.removeAll { it.name == draft.file.name && it.version == draft.file.version }
            versions.add(draft.file)
            return draft.file
        }

        override suspend fun remove(file: CatalogFile) {
            versions.remove(file)
            removed.add(file)
        }

        override suspend fun isAvailable(file: CatalogFile) = file !in missing

        override fun pathOf(file: CatalogFile): Path = Path.of(file.fileName)

        override suspend fun updateSourceDate(file: CatalogFile, sourceUpdatedOn: LocalDate?) {
            versions[versions.indexOf(file)] = file.copy(sourceUpdatedOn = sourceUpdatedOn)
        }
    }

    private companion object {
        val PATH: Path = Path.of("catalog.db.gz.part")
        val NEW_DATE: LocalDate = LocalDate.of(2026, 12, 20)

        fun file(version: Long, content: Char = 'b') = CatalogFile(
            name = CatalogFileName.CATALOG,
            version = ImportId(version),
            sizeBytes = 1_000,
            sha256 = Sha256("a".repeat(64)),
            contentFingerprint = Sha256(content.toString().repeat(64)),
            sourceUpdatedOn = null,
            generatedAt = Instant.parse("2026-12-18T03:00:00Z"),
        )
    }
}
