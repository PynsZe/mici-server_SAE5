package fr.univnantes.iut.info.mici.server.catalog.infrastructure

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import fr.univnantes.iut.info.mici.server.catalog.application.ImportCatalog
import fr.univnantes.iut.info.mici.server.catalog.domain.Dispensing
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportId
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportSummary
import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSource
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceFingerprint
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm.BdpmCatalogueSource
import fr.univnantes.iut.info.mici.server.testing.IntegrationDatabase
import fr.univnantes.iut.info.mici.server.testing.IntegrationDatabase.transaction
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.junit.jupiter.api.BeforeEach
import org.slf4j.LoggerFactory
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ExposedCatalogImportRepositoryIntegrationTest {

    private val repository = ExposedCatalogImportRepository(IntegrationDatabase.database)

    @BeforeEach
    fun emptyCatalog() {
        IntegrationDatabase.truncateTables()
    }

    @Test
    fun `a first import fills the catalog tables`() {
        val (_, summary) = import(FULL_SOURCE)

        assertEquals(
            expected = ImportSummary(importedProductCount = 2, importedPresentationCount = 2, newlyWithdrawnCount = 0),
            actual = summary,
        )
        val product = storedProduct(cisCode = CIS_A)
        assertEquals(expected = "MÉDICAMENT $CIS_A, comprimé", actual = product[MedicinalProductTable.name])
        assertEquals(expected = listOf("orale"), actual = product[MedicinalProductTable.administrationRoutes])
        assertEquals(expected = "active", actual = product[MedicinalProductTable.authorizationStatus])
        assertEquals(expected = LocalDate.of(2003, 9, 8), actual = product[MedicinalProductTable.authorizationDate])
        assertNull(product[MedicinalProductTable.withdrawnAt])
        val presentation = storedPresentation(cip13 = CIP_A)
        assertEquals(
            expected = product[MedicinalProductTable.id],
            actual = presentation[ProductPresentationTable.productId],
        )
        assertEquals(expected = "1466.29".toBigDecimal(), actual = presentation[ProductPresentationTable.priceEur])
        assertEquals(expected = 2, actual = count(ProductSubstanceTable))
        assertEquals(expected = 1, actual = count(SubstanceTable))
        assertEquals(expected = 2, actual = count(GenericGroupMemberTable))
        assertEquals(expected = mapOf(CIS_A to ATC_A), actual = storedAtcCodes())
        assertEquals(expected = setOf(CIS_A to LIST_I, CIS_A to HOSPITAL_ONLY), actual = storedDispensingConditions())
        assertEquals(expected = mapOf(CIS_A to HOSPITAL_ON_PRESCRIPTION), actual = storedDispensing())
    }

    @Test
    fun `an import without a product marks it and its presentations withdrawn, without deleting them`() {
        import(FULL_SOURCE)

        val (_, summary) = import(SOURCE_WITHOUT_B)

        assertEquals(expected = 2, actual = summary.newlyWithdrawnCount)
        assertNotNull(storedProduct(cisCode = CIS_B)[MedicinalProductTable.withdrawnAt])
        assertNotNull(storedPresentation(cip13 = CIP_B)[ProductPresentationTable.withdrawnAt])
        assertNull(storedProduct(cisCode = CIS_A)[MedicinalProductTable.withdrawnAt])
        assertEquals(expected = 2, actual = count(MedicinalProductTable))
    }

    @Test
    fun `a withdrawn product keeps the date it was first missed`() {
        import(FULL_SOURCE)
        import(SOURCE_WITHOUT_B)
        val firstMissed = storedProduct(cisCode = CIS_B)[MedicinalProductTable.withdrawnAt]

        val (_, summary) = import(SOURCE_WITHOUT_B)

        assertEquals(expected = 0, actual = summary.newlyWithdrawnCount)
        assertEquals(expected = firstMissed, actual = storedProduct(cisCode = CIS_B)[MedicinalProductTable.withdrawnAt])
    }

    @Test
    fun `a product published again is no longer withdrawn`() {
        import(FULL_SOURCE)
        import(SOURCE_WITHOUT_B)

        val (thirdImport, _) = import(FULL_SOURCE)

        val product = storedProduct(cisCode = CIS_B)
        assertNull(product[MedicinalProductTable.withdrawnAt])
        assertEquals(expected = thirdImport.value, actual = product[MedicinalProductTable.lastSeenImportId])
        assertNull(storedPresentation(cip13 = CIP_B)[ProductPresentationTable.withdrawnAt])
    }

    @Test
    fun `an import replaces the composition of its products`() {
        import(FULL_SOURCE)
        val newComposition = InMemoryCatalogueSource(
            products = listOf(product(cisCode = CIS_A), product(cisCode = CIS_B)),
            compositions = listOf(composition(cisCode = CIS_A, substanceCode = "02", substanceName = "CODÉINE")),
        )

        import(newComposition)

        val line = transaction { ProductSubstanceTable.selectAll().single() }
        assertEquals(expected = substanceId(code = "02"), actual = line[ProductSubstanceTable.substanceId])
        assertEquals(
            expected = storedProduct(cisCode = CIS_A)[MedicinalProductTable.id],
            actual = line[ProductSubstanceTable.productId],
        )
    }

    @Test
    fun `an import replaces the ATC code of its products`() {
        import(FULL_SOURCE)
        val newCodes = InMemoryCatalogueSource(
            products = listOf(product(cisCode = CIS_A), product(cisCode = CIS_B)),
            productAtcCodes = listOf(productAtc(cisCode = CIS_B, atcCode = ATC_B)),
        )

        import(newCodes)

        assertEquals(expected = mapOf(CIS_B to ATC_B), actual = storedAtcCodes())
    }

    @Test
    fun `an import replaces the dispensing conditions of its products`() {
        import(FULL_SOURCE)
        val newConditions = InMemoryCatalogueSource(
            products = listOf(product(cisCode = CIS_A), product(cisCode = CIS_B)),
            dispensingConditions = listOf(dispensingCondition(cisCode = CIS_B, label = LIST_I)),
        )

        import(newConditions)

        assertEquals(expected = setOf(CIS_B to LIST_I), actual = storedDispensingConditions())
        assertEquals(expected = mapOf(CIS_B to ON_PRESCRIPTION), actual = storedDispensing())
    }

    @Test
    fun `a dispensing condition repeated by the source is stored once`() {
        val source = InMemoryCatalogueSource(
            products = listOf(product(cisCode = CIS_A)),
            dispensingConditions = listOf(
                dispensingCondition(cisCode = CIS_A, label = LIST_I),
                dispensingCondition(cisCode = CIS_A, label = LIST_I),
            ),
        )

        import(source)

        assertEquals(expected = setOf(CIS_A to LIST_I), actual = storedDispensingConditions())
    }

    @Test
    fun `the sample import gives a product on prescription and a product kept for the hospital`() {
        import(BdpmCatalogueSource(directory = SAMPLE_FILES, updatedOn = null))

        assertEquals(
            expected = mapOf(
                HUMIRA to ON_PRESCRIPTION,
                PENTASA to ON_PRESCRIPTION,
                SAMPLE_FOR_HOSPITAL to Dispensing(isHospitalOnly = true, isPrescriptionOnly = false),
            ),
            actual = storedDispensing(),
        )
        assertEquals(expected = 4, actual = count(DispensingConditionTable))
    }

    @Test
    fun `a dispensing condition unknown to the rule is logged, a known one is not`() {
        val logs = ListAppender<ILoggingEvent>().apply { start() }
        val writerLogger = LoggerFactory.getLogger(CatalogWriter::class.java) as Logger
        val conditions = listOf(LIST_I, "renouvellement non restreint", "réservé à l'usage hospitalier")
        val source = InMemoryCatalogueSource(
            products = listOf(product(cisCode = CIS_A)),
            dispensingConditions = conditions.map { dispensingCondition(cisCode = CIS_A, label = it) },
        )

        writerLogger.addAppender(logs)
        val importId = try {
            import(source).first
        } finally {
            writerLogger.detachAppender(logs)
        }

        assertEquals(
            expected = listOf(
                "Import ${importId.value}: dispensing conditions unknown to the medication sheet, to add to " +
                    "Dispensing or to /catalog/dispensing-conditions-without-effect.txt: réservé à l'usage hospitalier",
            ),
            actual = logs.list.filter { it.level == Level.WARN }.map { it.formattedMessage },
        )
    }

    @Test
    fun `a withdrawn product keeps its ATC code and its dispensing conditions`() {
        import(FULL_SOURCE)

        import(InMemoryCatalogueSource(products = listOf(product(cisCode = CIS_B))))

        assertEquals(expected = mapOf(CIS_A to ATC_A), actual = storedAtcCodes())
        assertEquals(expected = setOf(CIS_A to LIST_I, CIS_A to HOSPITAL_ONLY), actual = storedDispensingConditions())
        assertEquals(expected = mapOf(CIS_A to HOSPITAL_ON_PRESCRIPTION), actual = storedDispensing())
    }

    @Test
    fun `a substance written in several ways keeps one name`() {
        val source = InMemoryCatalogueSource(
            products = listOf(product(cisCode = CIS_A), product(cisCode = CIS_B)),
            compositions = listOf(
                composition(cisCode = CIS_A, substanceCode = "86571", substanceName = "TRAMADOL (CHLORHYDRATE DE)"),
                composition(cisCode = CIS_B, substanceCode = "86571", substanceName = "CHLORHYDRATE DE TRAMADOL"),
            ),
        )

        import(source)

        val substance = transaction { SubstanceTable.selectAll().single() }
        assertEquals(expected = "CHLORHYDRATE DE TRAMADOL", actual = substance[SubstanceTable.name])
    }

    @Test
    fun `lines of an unknown product are skipped, and their generic group is kept`() {
        val source = InMemoryCatalogueSource(
            products = listOf(product(cisCode = CIS_A)),
            presentations = listOf(
                presentation(cisCode = CIS_A, cip13 = CIP_A),
                presentation(cisCode = CIS_UNKNOWN, cip13 = CIP_B),
            ),
            genericGroupMembers = listOf(
                groupMember(groupCode = "1", cisCode = CIS_A, genericType = 0),
                groupMember(groupCode = "2", cisCode = CIS_UNKNOWN, genericType = 0),
            ),
            productAtcCodes = listOf(
                productAtc(cisCode = CIS_A, atcCode = ATC_A),
                productAtc(cisCode = CIS_UNKNOWN, atcCode = ATC_B),
            ),
            dispensingConditions = listOf(
                dispensingCondition(cisCode = CIS_A, label = LIST_I),
                dispensingCondition(cisCode = CIS_UNKNOWN, label = HOSPITAL_ONLY),
            ),
        )

        val (_, summary) = import(source)

        assertEquals(expected = 1, actual = summary.importedPresentationCount)
        assertEquals(expected = 1, actual = count(ProductPresentationTable))
        assertEquals(
            expected = setOf("1", "2"),
            actual = transaction { GenericGroupTable.selectAll().map { it[GenericGroupTable.groupCode] }.toSet() },
        )
        assertEquals(expected = 1, actual = count(GenericGroupMemberTable))
        assertEquals(expected = mapOf(CIS_A to ATC_A), actual = storedAtcCodes())
        assertEquals(expected = setOf(CIS_A to LIST_I), actual = storedDispensingConditions())
    }

    @Test
    fun `a successful import records the date and the fingerprint of its source`() {
        val source = DatedCatalogueSource(
            source = FingerprintedCatalogueSource(
                source = InMemoryCatalogueSource(products = listOf(product(cisCode = CIS_A))),
                fingerprint = FINGERPRINT_A,
            ),
            updatedOn = SOURCE_DATE,
        )

        runBlocking { ImportCatalog(repository)(source) }

        val import = transaction { CatalogImportTable.selectAll().single() }
        assertEquals(expected = SUCCEEDED, actual = import[CatalogImportTable.status])
        assertEquals(expected = SOURCE_DATE, actual = import[CatalogImportTable.sourceUpdatedOn])
        assertEquals(expected = FINGERPRINT_A.value, actual = import[CatalogImportTable.sourceFingerprint])
        assertNotNull(import[CatalogImportTable.finishedAt])
    }

    @Test
    fun `an import without a date keeps the date of the last successful import`() {
        runBlocking {
            ImportCatalog(repository)(DatedCatalogueSource(source = sourceWith(FINGERPRINT_A), updatedOn = SOURCE_DATE))
            ImportCatalog(repository)(sourceWith(FINGERPRINT_A))
        }

        assertEquals(expected = listOf(SOURCE_DATE, SOURCE_DATE), actual = storedSourceDates().values.toList())
    }

    @Test
    fun `a first import without a date has no date`() {
        runBlocking { ImportCatalog(repository)(sourceWith(FINGERPRINT_A)) }

        assertEquals(expected = listOf(null), actual = storedSourceDates().values.toList())
    }

    @Test
    fun `there is no last fingerprint before the first successful import`() {
        transaction { insertImport(status = FAILED, sourceFingerprint = FINGERPRINT_A.value) }

        assertNull(runBlocking { repository.lastSucceededFingerprint() })
    }

    @Test
    fun `the last fingerprint is the one of the last successful import, a later failure aside`() {
        runBlocking {
            ImportCatalog(repository)(sourceWith(fingerprint = FINGERPRINT_A))
            ImportCatalog(repository)(sourceWith(fingerprint = FINGERPRINT_B))
        }
        assertFailsWith<IllegalStateException> {
            runBlocking { ImportCatalog(repository)(CutCatalogueSource(sourceWith(fingerprint = FINGERPRINT_A))) }
        }

        assertEquals(expected = FINGERPRINT_B, actual = runBlocking { repository.lastSucceededFingerprint() })
    }

    @Test
    fun `there is no last fingerprint when the last successful import was made before the fingerprints`() {
        transaction {
            insertImport(status = SUCCEEDED, sourceFingerprint = FINGERPRINT_A.value)
            insertImport(status = SUCCEEDED, sourceFingerprint = null)
        }

        assertNull(runBlocking { repository.lastSucceededFingerprint() })
    }

    @Test
    fun `a new date of the source goes to the last successful import only`() {
        val earlier = transaction { insertImport(status = SUCCEEDED, sourceUpdatedOn = SOURCE_DATE) }
        val last = transaction { insertImport(status = SUCCEEDED, sourceUpdatedOn = SOURCE_DATE) }
        val failed = transaction { insertImport(status = FAILED) }

        runBlocking { repository.updateLastSucceededSourceDate(NEW_SOURCE_DATE) }

        assertEquals(
            expected = mapOf(earlier to SOURCE_DATE, last to NEW_SOURCE_DATE, failed to null),
            actual = storedSourceDates(),
        )
    }

    @Test
    fun `a new date of the source changes nothing before the first successful import`() {
        val failed = transaction { insertImport(status = FAILED) }

        runBlocking { repository.updateLastSucceededSourceDate(NEW_SOURCE_DATE) }

        assertEquals(expected = mapOf(failed to null), actual = storedSourceDates())
    }

    @Test
    fun `a failed import changes nothing in the catalog and is recorded as failed`() {
        val (firstImport, _) = import(FULL_SOURCE)
        val cutSource = CutCatalogueSource(RENAMED_SOURCE)

        assertFailsWith<IllegalStateException> { runBlocking { ImportCatalog(repository)(cutSource) } }

        val product = storedProduct(cisCode = CIS_A)
        assertEquals(expected = "MÉDICAMENT $CIS_A, comprimé", actual = product[MedicinalProductTable.name])
        assertEquals(expected = firstImport.value, actual = product[MedicinalProductTable.lastSeenImportId])
        assertEquals(expected = 2, actual = count(ProductSubstanceTable))
        assertEquals(expected = mapOf(CIS_A to ATC_A), actual = storedAtcCodes())
        assertEquals(expected = setOf(CIS_A to LIST_I, CIS_A to HOSPITAL_ONLY), actual = storedDispensingConditions())
        assertEquals(expected = mapOf(CIS_A to HOSPITAL_ON_PRESCRIPTION), actual = storedDispensing())
        val failed = transaction {
            CatalogImportTable.selectAll().where { CatalogImportTable.id neq firstImport.value }.single()
        }
        assertEquals(expected = FAILED, actual = failed[CatalogImportTable.status])
        assertEquals(expected = "the file is cut", actual = failed[CatalogImportTable.errorMessage])
    }

    @Test
    fun `an import fails at once while another one holds the lock`() {
        IntegrationDatabase.jdbcConnection().use { otherImport ->
            otherImport.prepareStatement("SELECT pg_advisory_lock(?)").use { statement ->
                statement.setLong(1, CatalogWriter.IMPORT_LOCK_KEY)
                statement.executeQuery().close()
            }

            val error = assertFailsWith<IllegalStateException> { import(FULL_SOURCE) }

            assertEquals(expected = "Another catalog import is running", actual = error.message)
        }
        assertEquals(expected = 0, actual = count(MedicinalProductTable))
    }

    @Test
    fun `the active products are the ones not withdrawn`() {
        assertEquals(expected = 0, actual = runBlocking { repository.activeProductCount() })
        import(FULL_SOURCE)
        import(SOURCE_WITHOUT_B)

        assertEquals(expected = 1, actual = runBlocking { repository.activeProductCount() })
    }

    @Test
    fun `finishing an unknown import is refused`() {
        assertFailsWith<IllegalStateException> { runBlocking { repository.fail(ImportId(UNKNOWN_IMPORT), "error") } }
    }

    // Starts an import and stores the source, without marking it succeeded: what the tests of store need
    private fun import(source: CatalogueSource): Pair<ImportId, ImportSummary> = runBlocking {
        val importId = repository.start(source = source.name)
        importId to repository.store(importId = importId, source = source)
    }

    private fun sourceWith(fingerprint: SourceFingerprint) = FingerprintedCatalogueSource(
        source = InMemoryCatalogueSource(products = listOf(product(cisCode = CIS_A), product(cisCode = CIS_B))),
        fingerprint = fingerprint,
    )

    private fun storedProduct(cisCode: String): ResultRow = transaction {
        MedicinalProductTable.selectAll().where { MedicinalProductTable.cisCode eq cisCode }.single()
    }

    private fun storedPresentation(cip13: String): ResultRow = transaction {
        ProductPresentationTable.selectAll().where { ProductPresentationTable.cip13 eq cip13 }.single()
    }

    private fun substanceId(code: String): Long = transaction {
        SubstanceTable.selectAll().where { SubstanceTable.substanceCode eq code }.single()[SubstanceTable.id]
    }

    private fun storedAtcCodes(): Map<String, String> = transaction {
        (ProductAtcTable innerJoin MedicinalProductTable)
            .selectAll()
            .associate { row -> row[MedicinalProductTable.cisCode] to row[ProductAtcTable.atcCode] }
    }

    private fun storedDispensingConditions(): Set<Pair<String, String>> = transaction {
        (DispensingConditionTable innerJoin MedicinalProductTable)
            .selectAll()
            .map { row -> row[MedicinalProductTable.cisCode] to row[DispensingConditionTable.label] }
            .toSet()
    }

    private fun storedDispensing(): Map<String, Dispensing> = transaction {
        (ProductDispensingTable innerJoin MedicinalProductTable)
            .selectAll()
            .associate { row ->
                row[MedicinalProductTable.cisCode] to Dispensing(
                    isHospitalOnly = row[ProductDispensingTable.hospitalOnly],
                    isPrescriptionOnly = row[ProductDispensingTable.prescriptionOnly],
                )
            }
    }

    private fun storedSourceDates(): Map<Long, LocalDate?> = transaction {
        CatalogImportTable.selectAll().orderBy(CatalogImportTable.id).associate { row ->
            row[CatalogImportTable.id] to row[CatalogImportTable.sourceUpdatedOn]
        }
    }

    private fun count(table: Table): Int = transaction { table.selectAll().count().toInt() }

    private companion object {
        const val CIS_A = "60000001"
        const val CIS_B = "60000002"
        const val CIS_UNKNOWN = "69999999"
        const val HUMIRA = "60234100"
        const val PENTASA = "61000001"
        const val SAMPLE_FOR_HOSPITAL = "62000002"
        const val CIP_A = "3400930000001"
        const val CIP_B = "3400930000002"
        const val ATC_A = "L04AB04"
        const val ATC_B = "A07EC02"
        const val LIST_I = "liste I"
        const val HOSPITAL_ONLY = "réservé à l'usage HOSPITALIER"
        const val UNKNOWN_IMPORT = 999L
        const val SUCCEEDED = "succeeded"
        const val FAILED = "failed"
        val SOURCE_DATE: LocalDate = LocalDate.of(2026, 11, 27)
        val NEW_SOURCE_DATE: LocalDate = LocalDate.of(2026, 12, 17)
        val FINGERPRINT_A = SourceFingerprint("a".repeat(64))
        val FINGERPRINT_B = SourceFingerprint("b".repeat(64))
        val ON_PRESCRIPTION = Dispensing(isHospitalOnly = false, isPrescriptionOnly = true)
        val HOSPITAL_ON_PRESCRIPTION = Dispensing(isHospitalOnly = true, isPrescriptionOnly = true)

        val FULL_SOURCE = InMemoryCatalogueSource(
            products = listOf(product(cisCode = CIS_A), product(cisCode = CIS_B)),
            presentations = listOf(
                presentation(cisCode = CIS_A, cip13 = CIP_A),
                presentation(cisCode = CIS_B, cip13 = CIP_B),
            ),
            compositions = listOf(
                composition(cisCode = CIS_A),
                composition(cisCode = CIS_B),
            ),
            genericGroupMembers = listOf(
                groupMember(groupCode = "1", cisCode = CIS_A, genericType = 0),
                groupMember(groupCode = "1", cisCode = CIS_B),
            ),
            productAtcCodes = listOf(productAtc(cisCode = CIS_A, atcCode = ATC_A)),
            dispensingConditions = listOf(
                dispensingCondition(cisCode = CIS_A, label = LIST_I),
                dispensingCondition(cisCode = CIS_A, label = HOSPITAL_ONLY),
            ),
        )

        // Renames CIS_A and drops its composition, ATC code and conditions: what a failed import must not keep
        val RENAMED_SOURCE = InMemoryCatalogueSource(
            products = listOf(product(cisCode = CIS_A, name = "NOUVEAU NOM"), product(cisCode = CIS_B)),
        )

        val SOURCE_WITHOUT_B = InMemoryCatalogueSource(
            products = listOf(product(cisCode = CIS_A)),
            presentations = listOf(presentation(cisCode = CIS_A, cip13 = CIP_A)),
            compositions = listOf(composition(cisCode = CIS_A)),
            genericGroupMembers = listOf(groupMember(groupCode = "1", cisCode = CIS_A, genericType = 0)),
        )
    }
}
