package fr.univnantes.iut.info.mici.server.catalog.application

import fr.univnantes.iut.info.mici.server.catalog.domain.AuthorizationStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode
import fr.univnantes.iut.info.mici.server.catalog.domain.ProductMarketingStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.CatalogImportRepository
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportId
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportSummary
import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSource
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceComposition
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceDispensingCondition
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceFingerprint
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceGenericGroupMember
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourcePresentation
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceProduct
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceProductAtc
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class ImportCatalogTest {

    private val sourceDate = LocalDate.of(2026, 12, 10)
    private val summary =
        ImportSummary(importedProductCount = 2, importedPresentationCount = 0, newlyWithdrawnCount = 0)

    @Test
    fun `starts, stores, then marks the import as succeeded with the date of the source`() {
        val repository = RecordingRepository(storedSummary = summary)

        val result = runBlocking { ImportCatalog(repository)(FakeSource(productCount = 2, updatedOn = sourceDate)) }

        assertEquals(expected = summary, actual = result)
        assertEquals(
            expected = listOf("start bdpm", "store 7", "succeed 7 $sourceDate"),
            actual = repository.calls,
        )
    }

    @Test
    fun `marks the import as succeeded with the fingerprint of the source`() {
        val repository = RecordingRepository(storedSummary = summary)

        runBlocking { ImportCatalog(repository)(FakeSource(productCount = 2)) }

        assertEquals(expected = FINGERPRINT, actual = repository.succeededFingerprint)
    }

    @Test
    fun `marks the import as failed, before storing anything, when the fingerprint cannot be computed`() {
        val repository = RecordingRepository(storedSummary = summary)
        val source = FakeSource(productCount = 2, fingerprintError = IllegalStateException("CIS_bdpm.txt is missing"))

        assertFailsWith<IllegalStateException> { runBlocking { ImportCatalog(repository)(source) } }

        assertEquals(expected = listOf("start bdpm", "fail 7"), actual = repository.calls)
        assertEquals(expected = "CIS_bdpm.txt is missing", actual = repository.failMessage)
    }

    @Test
    fun `marks the import as succeeded without a date when the source gives none`() {
        val repository = RecordingRepository(storedSummary = summary)

        runBlocking { ImportCatalog(repository)(FakeSource(productCount = 2, updatedOn = null)) }

        assertEquals(expected = "succeed 7 no date", actual = repository.calls.last())
    }

    @Test
    fun `refuses an empty source before storing anything`() {
        val repository = RecordingRepository(storedSummary = summary)

        assertFailsWith<IllegalStateException> {
            runBlocking { ImportCatalog(repository)(FakeSource(productCount = 0)) }
        }

        assertEquals(expected = listOf("start bdpm", "fail 7"), actual = repository.calls)
    }

    @Test
    fun `refuses a source with more than 10 percent fewer products than the catalog`() {
        val repository = RecordingRepository(storedSummary = summary, activeProducts = 1_000)

        assertFailsWith<IllegalStateException> {
            runBlocking { ImportCatalog(repository)(FakeSource(productCount = 899)) }
        }

        assertEquals(expected = listOf("start bdpm", "fail 7"), actual = repository.calls)
    }

    @Test
    fun `marks the import as failed with the reason, then throws the same error, when storing fails`() {
        val storeError = IllegalStateException("unknown status 'Autorisation inconnue'")
        val repository = RecordingRepository(storedSummary = summary, storeError = storeError)

        val thrown = assertFailsWith<IllegalStateException> {
            runBlocking { ImportCatalog(repository)(FakeSource(productCount = 2)) }
        }

        assertSame(expected = storeError, actual = thrown)
        assertEquals(expected = listOf("start bdpm", "store 7", "fail 7"), actual = repository.calls)
        assertEquals(expected = "unknown status 'Autorisation inconnue'", actual = repository.failMessage)
    }

    @Test
    fun `keeps the first error, with the failure to record it attached, when marking the import as failed fails too`() {
        val storeError = IllegalStateException("file truncated")
        val failError = IllegalStateException("database unreachable")
        val repository = RecordingRepository(storedSummary = summary, storeError = storeError, failError = failError)

        val thrown = assertFailsWith<IllegalStateException> {
            runBlocking { ImportCatalog(repository)(FakeSource(productCount = 2)) }
        }

        assertSame(expected = storeError, actual = thrown)
        assertEquals(expected = listOf(failError), actual = thrown.suppressed.toList())
    }

    /** Records the calls that change an import, as "name argument...", and fails on demand. */
    private class RecordingRepository(
        private val storedSummary: ImportSummary,
        private val activeProducts: Int = 0,
        private val storeError: Exception? = null,
        private val failError: Exception? = null,
    ) : CatalogImportRepository {
        val calls = mutableListOf<String>()
        var failMessage: String? = null
        var succeededFingerprint: SourceFingerprint? = null

        override suspend fun start(source: String): ImportId {
            calls += "start $source"
            return ImportId(7L)
        }

        override suspend fun store(importId: ImportId, source: CatalogueSource): ImportSummary {
            calls += "store ${importId.value}"
            storeError?.let { throw it }
            return storedSummary
        }

        override suspend fun succeed(importId: ImportId, sourceUpdatedOn: LocalDate?, fingerprint: SourceFingerprint) {
            calls += "succeed ${importId.value} ${sourceUpdatedOn ?: "no date"}"
            succeededFingerprint = fingerprint
        }

        override suspend fun fail(importId: ImportId, message: String) {
            calls += "fail ${importId.value}"
            failMessage = message
            failError?.let { throw it }
        }

        override suspend fun activeProductCount(): Int = activeProducts

        override suspend fun lastSucceededFingerprint(): SourceFingerprint? = null

        override suspend fun updateLastSucceededSourceDate(sourceUpdatedOn: LocalDate) = Unit
    }

    /** Source named bdpm with [productCount] products and nothing else, whose fingerprint is [FINGERPRINT]. */
    private class FakeSource(
        private val productCount: Int,
        private val updatedOn: LocalDate? = null,
        private val fingerprintError: Exception? = null,
    ) : CatalogueSource {
        override val name = "bdpm"

        override fun fingerprint(): SourceFingerprint = fingerprintError?.let { throw it } ?: FINGERPRINT

        override fun updatedOn(): LocalDate? = updatedOn

        override fun products(): Sequence<SourceProduct> = (1..productCount).asSequence().map { index ->
            SourceProduct(
                cisCode = CisCode(index.toString().padStart(length = 8, padChar = '6')),
                name = "PRODUCT $index",
                pharmaceuticalForm = null,
                administrationRoutes = emptyList(),
                authorizationStatus = AuthorizationStatus.ACTIVE,
                marketingStatus = ProductMarketingStatus.MARKETED,
                authorizationDate = null,
            )
        }

        override fun presentations(): Sequence<SourcePresentation> = emptySequence()

        override fun compositions(): Sequence<SourceComposition> = emptySequence()

        override fun genericGroupMembers(): Sequence<SourceGenericGroupMember> = emptySequence()

        override fun productAtcCodes(): Sequence<SourceProductAtc> = emptySequence()

        override fun dispensingConditions(): Sequence<SourceDispensingCondition> = emptySequence()
    }

    private companion object {
        val FINGERPRINT = SourceFingerprint("0123456789abcdef".repeat(4))
    }
}
