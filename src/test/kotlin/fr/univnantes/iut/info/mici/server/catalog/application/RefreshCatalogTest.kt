package fr.univnantes.iut.info.mici.server.catalog.application

import fr.univnantes.iut.info.mici.server.catalog.domain.AuthorizationStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode
import fr.univnantes.iut.info.mici.server.catalog.domain.ProductMarketingStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.CatalogImportRepository
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.CatalogRefresh
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportId
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportSummary
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileBuilder
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileDraft
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileName
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileRepository
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.Sha256
import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSource
import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSourceFetcher
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceComposition
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceDispensingCondition
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceFingerprint
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceGenericGroupMember
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourcePresentation
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceProduct
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceProductAtc
import kotlinx.coroutines.runBlocking
import java.nio.file.Path
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class RefreshCatalogTest {

    private val files = InMemoryCatalogFiles()

    @Test
    fun `imports nothing when the source has the fingerprint of the last successful import`() {
        val repository = RecordingRepository(lastFingerprint = FINGERPRINT)
        files.versions += FILE

        val result = runBlocking { refresh(repository = repository)() }

        assertEquals(expected = CatalogRefresh.Unchanged(publishedFiles = emptyList()), actual = result)
        assertEquals(expected = emptyList(), actual = repository.calls)
    }

    @Test
    fun `generates the files when the source did not change, so that a failed generation is done again`() {
        val repository = RecordingRepository(lastFingerprint = FINGERPRINT)

        val result = runBlocking { refresh(repository = repository)() }

        assertEquals(expected = CatalogRefresh.Unchanged(publishedFiles = listOf(FILE)), actual = result)
        assertEquals(expected = listOf(FILE), actual = files.versions)
    }

    @Test
    fun `gives the new date of an unchanged source to the last import and to the last version of the files`() {
        val repository = RecordingRepository(lastFingerprint = FINGERPRINT)
        files.versions += FILE

        val result = runBlocking { refresh(repository = repository, fetcher = FakeFetcher(updatedOn = NEW_DATE))() }

        assertEquals(expected = CatalogRefresh.Unchanged(publishedFiles = emptyList()), actual = result)
        assertEquals(expected = listOf("update source date $NEW_DATE"), actual = repository.calls)
        assertEquals(expected = listOf(FILE.copy(sourceUpdatedOn = NEW_DATE)), actual = files.versions)
    }

    @Test
    fun `imports the source when its fingerprint changed`() {
        val repository = RecordingRepository(lastFingerprint = OTHER_FINGERPRINT)

        val result = runBlocking { refresh(repository = repository)() }

        assertEquals(
            expected = CatalogRefresh.Imported(summary = SUMMARY, publishedFiles = listOf(FILE)),
            actual = result,
        )
        assertEquals(expected = listOf("start", "store", "succeed $FINGERPRINT_VALUE"), actual = repository.calls)
    }

    @Test
    fun `imports the source when no successful import has a fingerprint yet`() {
        val repository = RecordingRepository(lastFingerprint = null)

        val result = runBlocking { refresh(repository = repository)() }

        assertEquals(
            expected = CatalogRefresh.Imported(summary = SUMMARY, publishedFiles = listOf(FILE)),
            actual = result,
        )
    }

    @Test
    fun `throws the error of the download, without starting an import`() {
        val repository = RecordingRepository(lastFingerprint = null)
        val downloadError = IllegalStateException("Download failed: HTTP 503 Service Unavailable")

        val thrown = assertFailsWith<IllegalStateException> {
            runBlocking { refresh(repository = repository, fetcher = FakeFetcher(error = downloadError))() }
        }

        assertSame(expected = downloadError, actual = thrown)
        assertEquals(expected = emptyList(), actual = repository.calls)
        assertEquals(expected = emptyList(), actual = files.versions)
    }

    @Test
    fun `throws the error of the import, which is recorded as failed`() {
        val storeError = IllegalStateException("unknown status")
        val repository = RecordingRepository(lastFingerprint = null, storeError = storeError)

        val thrown = assertFailsWith<IllegalStateException> { runBlocking { refresh(repository = repository)() } }

        assertSame(expected = storeError, actual = thrown)
        assertEquals(expected = listOf("start", "store", "fail"), actual = repository.calls)
        assertEquals(expected = emptyList(), actual = files.versions)
    }

    @Test
    fun `throws the error of the generation, after a successful import`() {
        val repository = RecordingRepository(lastFingerprint = null)
        val publishError = IllegalStateException("disk full")
        files.failure = publishError

        val thrown = assertFailsWith<IllegalStateException> { runBlocking { refresh(repository = repository)() } }

        assertSame(expected = publishError, actual = thrown)
        assertEquals(expected = listOf("start", "store", "succeed $FINGERPRINT_VALUE"), actual = repository.calls)
    }

    private fun refresh(repository: RecordingRepository, fetcher: CatalogueSourceFetcher = FakeFetcher()) =
        RefreshCatalog(
            fetcher = fetcher,
            catalogImport = repository,
            importCatalog = ImportCatalog(repository),
            generateCatalogFiles = GenerateCatalogFiles(builder = OneFileBuilder(repository), filesRepository = files),
        )

    /** Always builds [FILE], with the date of the last import, like the real builder: the content does not matter. */
    private class OneFileBuilder(private val repository: RecordingRepository) : CatalogFileBuilder {
        override suspend fun build(name: CatalogFileName) =
            CatalogFileDraft(file = FILE.copy(sourceUpdatedOn = repository.sourceDate), path = Path.of("part"))

        override suspend fun discard(draft: CatalogFileDraft) = Unit
    }

    /** Published versions kept in memory, and fails to publish on demand. */
    private class InMemoryCatalogFiles : CatalogFileRepository {
        val versions = mutableListOf<CatalogFile>()
        var failure: Exception? = null

        override suspend fun published(name: CatalogFileName) = versions.filter { it.name == name }

        override suspend fun publish(draft: CatalogFileDraft): CatalogFile {
            failure?.let { throw it }
            versions += draft.file
            return draft.file
        }

        override suspend fun remove(file: CatalogFile) {
            versions -= file
        }

        override suspend fun isAvailable(file: CatalogFile) = true

        override fun pathOf(file: CatalogFile): Path = Path.of(file.fileName)

        override suspend fun updateSourceDate(file: CatalogFile, sourceUpdatedOn: LocalDate?) {
            versions[versions.indexOf(file)] = file.copy(sourceUpdatedOn = sourceUpdatedOn)
        }
    }

    /** Gives a source with one product, the fingerprint [FINGERPRINT] and [updatedOn], or fails like a download. */
    private class FakeFetcher(private val error: Exception? = null, private val updatedOn: LocalDate? = null) :
        CatalogueSourceFetcher {
        override suspend fun <T> withSource(block: suspend (CatalogueSource) -> T): T {
            error?.let { throw it }
            return block(OneProductSource(updatedOn))
        }
    }

    /** Records the calls that change an import, and fails to store on demand. */
    private class RecordingRepository(
        private val lastFingerprint: SourceFingerprint?,
        private val storeError: Exception? = null,
    ) : CatalogImportRepository {
        val calls = mutableListOf<String>()
        var sourceDate: LocalDate? = null

        override suspend fun start(source: String): ImportId {
            calls += "start"
            return ImportId(1L)
        }

        override suspend fun store(importId: ImportId, source: CatalogueSource): ImportSummary {
            calls += "store"
            storeError?.let { throw it }
            return SUMMARY
        }

        override suspend fun succeed(importId: ImportId, sourceUpdatedOn: LocalDate?, fingerprint: SourceFingerprint) {
            calls += "succeed ${fingerprint.value}"
        }

        override suspend fun fail(importId: ImportId, message: String) {
            calls += "fail"
        }

        override suspend fun activeProductCount(): Int = 0

        override suspend fun lastSucceededFingerprint(): SourceFingerprint? = lastFingerprint

        override suspend fun updateLastSucceededSourceDate(sourceUpdatedOn: LocalDate) {
            calls += "update source date $sourceUpdatedOn"
            sourceDate = sourceUpdatedOn
        }
    }

    private class OneProductSource(private val updatedOn: LocalDate?) : CatalogueSource {
        override val name = "bdpm"

        override fun updatedOn(): LocalDate? = updatedOn

        override fun fingerprint(): SourceFingerprint = FINGERPRINT

        override fun products(): Sequence<SourceProduct> = sequenceOf(
            SourceProduct(
                cisCode = CisCode("60000001"),
                name = "PRODUCT",
                pharmaceuticalForm = null,
                administrationRoutes = emptyList(),
                authorizationStatus = AuthorizationStatus.ACTIVE,
                marketingStatus = ProductMarketingStatus.MARKETED,
                authorizationDate = null,
            ),
        )

        override fun presentations(): Sequence<SourcePresentation> = emptySequence()

        override fun compositions(): Sequence<SourceComposition> = emptySequence()

        override fun genericGroupMembers(): Sequence<SourceGenericGroupMember> = emptySequence()

        override fun productAtcCodes(): Sequence<SourceProductAtc> = emptySequence()

        override fun dispensingConditions(): Sequence<SourceDispensingCondition> = emptySequence()
    }

    private companion object {
        const val FINGERPRINT_VALUE = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        val FINGERPRINT = SourceFingerprint(FINGERPRINT_VALUE)
        val OTHER_FINGERPRINT = SourceFingerprint("f".repeat(64))
        val NEW_DATE: LocalDate = LocalDate.of(2026, 12, 20)
        val SUMMARY = ImportSummary(importedProductCount = 1, importedPresentationCount = 0, newlyWithdrawnCount = 0)
        val FILE = CatalogFile(
            name = CatalogFileName.CATALOG,
            version = ImportId(1L),
            sizeBytes = 1_000,
            sha256 = Sha256("a".repeat(64)),
            contentFingerprint = Sha256("b".repeat(64)),
            sourceUpdatedOn = null,
            generatedAt = Instant.parse("2026-12-18T03:00:00Z"),
        )
    }
}
