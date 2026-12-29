package fr.univnantes.iut.info.mici.server.catalog.infrastructure.publication

import fr.univnantes.iut.info.mici.server.catalog.application.GenerateCatalogFiles
import fr.univnantes.iut.info.mici.server.catalog.application.ImportCatalog
import fr.univnantes.iut.info.mici.server.catalog.application.RefreshCatalog
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.CatalogRefresh
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileDraft
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileName
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.Sha256
import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSource
import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSourceFetcher
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.CatalogFileTable
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.CatalogImportTable
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.DatedCatalogueSource
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.ExposedCatalogImportRepository
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.InMemoryCatalogueSource
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.SAMPLE_FILES
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm.BdpmCatalogueSource
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.composition
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.dispensingCondition
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.presentation
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.product
import fr.univnantes.iut.info.mici.server.testing.IntegrationDatabase
import fr.univnantes.iut.info.mici.server.testing.IntegrationDatabase.transaction
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.security.MessageDigest
import java.sql.Connection
import java.sql.DriverManager
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.HexFormat
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

// From a small import to the files the phone downloads (docs/api-catalog.md, « Fichiers publiés »)
class CatalogFileGenerationIntegrationTest {

    // A new folder for each test, since JUnit creates an instance per test
    private val directory: Path = Files.createTempDirectory("catalog-files")

    private val importRepository = ExposedCatalogImportRepository(IntegrationDatabase.database)

    private val importCatalog = ImportCatalog(importRepository)

    private val filesRepository = ExposedCatalogFileRepository(IntegrationDatabase.database, directory)

    @BeforeEach
    fun emptyCatalog() {
        IntegrationDatabase.truncateTables()
    }

    @AfterEach
    fun deleteFiles() {
        directory.toFile().deleteRecursively()
    }

    @Test
    fun `the sample import gives a catalog file that SQLite opens, with its size and its sha256`() {
        import(DatedCatalogueSource(BdpmCatalogueSource(directory = SAMPLE_FILES, updatedOn = null), SOURCE_DATE))

        val file = generate().single()

        val path = directory.resolve(file.fileName)
        assertEquals(expected = listOf(file.fileName), actual = filesOnDisk())
        assertEquals(expected = Files.size(path), actual = file.sizeBytes)
        assertEquals(expected = sha256Of(path), actual = file.sha256.value)
        assertEquals(expected = listOf(file), actual = publishedRows())
        withSqlite(path) {
            assertEquals(expected = PUBLISHED_COLUMNS, actual = columns())
            assertEquals(expected = listOf(listOf<Any?>(1)), actual = rows("PRAGMA user_version"))
            assertEquals(expected = emptyList(), actual = rows("SELECT name FROM sqlite_master WHERE type = 'index'"))
            assertEquals(
                expected = listOf(listOf<Any?>("catalog", 1, 1, "2026-11-27", GENERATED_AT.toString())),
                actual = rows("SELECT * FROM catalog_info"),
            )
            assertEquals(expected = listOf(listOf<Any?>(3)), actual = rows("SELECT count(*) FROM medicinal_product"))
        }
    }

    @Test
    fun `the sample import publishes the ATC class and the dispensing of adalimumab`() {
        import(BdpmCatalogueSource(directory = SAMPLE_FILES, updatedOn = null))

        val file = generate().single()

        withSqlite(directory.resolve(file.fileName)) {
            assertEquals(
                expected = listOf(listOf<Any?>("L04AB04", "Anti-TNF alpha", 1, 0, 1)),
                actual = rows(
                    "SELECT a.atc_code, c.label, c.is_biotherapy, m.hospital_only, m.prescription_only " +
                        "FROM medicinal_product m JOIN product_atc a USING (cis_code) " +
                        "JOIN atc_class c ON c.atc_prefix = 'L04AB' WHERE m.cis_code = '$HUMIRA'",
                ),
            )
            assertEquals(
                expected = listOf(listOf<Any?>(1)),
                actual = rows("SELECT hospital_only FROM medicinal_product WHERE cis_code = '$SAMPLE_WITHOUT_ATC'"),
            )
        }
    }

    @Test
    fun `a product without dispensing condition has neither hospital_only nor prescription_only`() {
        import(InMemoryCatalogueSource(products = listOf(product(cisCode = CIS))))

        val file = generate().single()

        withSqlite(directory.resolve(file.fileName)) {
            assertEquals(
                expected = listOf(listOf(null, null)),
                actual = rows("SELECT hospital_only, prescription_only FROM medicinal_product"),
            )
        }
    }

    @Test
    fun `withdrawn products are published, withdrawn presentations are not`() {
        val cisCodes = (1..20).map { "%08d".format(Locale.ROOT, 60_000_000 + it) }
        import(
            InMemoryCatalogueSource(
                products = cisCodes.map { product(it) },
                presentations = cisCodes.mapIndexed { index, cis -> presentation(cisCode = cis, cip13 = cip13(index)) },
            ),
        )
        val kept = cisCodes.dropLast(1)
        import(
            InMemoryCatalogueSource(
                products = kept.map { product(it) },
                presentations = kept.mapIndexed { index, cis -> presentation(cisCode = cis, cip13 = cip13(index)) },
            ),
        )

        val file = generate().single()

        withSqlite(directory.resolve(file.fileName)) {
            assertEquals(
                expected = listOf(listOf<Any?>(20, 1)),
                actual = rows("SELECT count(*), count(withdrawn_at) FROM medicinal_product"),
            )
            assertEquals(
                expected = listOf(listOf<Any?>(19, 1467.31)),
                actual = rows("SELECT count(*), max(price_with_fees_eur) FROM product_presentation"),
            )
        }
    }

    @Test
    fun `lines that differ only by the dosage become one in product_substance`() {
        val twoDosages =
            listOf(composition(cisCode = CIS), composition(cisCode = CIS).copy(dosage = "1 g", linkNumber = 2))
        import(InMemoryCatalogueSource(products = listOf(product(cisCode = CIS)), compositions = twoDosages))

        val file = generate().single()

        withSqlite(directory.resolve(file.fileName)) {
            assertEquals(
                expected = listOf(listOf<Any?>(CIS, "01", "SA")),
                actual = rows("SELECT * FROM product_substance"),
            )
        }
    }

    @Test
    fun `a second import without change creates no version`() {
        val source = BdpmCatalogueSource(directory = SAMPLE_FILES, updatedOn = null)
        import(source)
        val first = generate()
        import(source)

        val second = generate()

        assertEquals(expected = 1, actual = first.size)
        assertEquals(expected = emptyList(), actual = second)
        assertEquals(expected = first, actual = publishedRows())
        assertEquals(expected = first.map { it.fileName }, actual = filesOnDisk())
    }

    @Test
    fun `a file deleted from the disk is published again under the same version`() {
        import(BdpmCatalogueSource(directory = SAMPLE_FILES, updatedOn = null))
        val first = generate()
        Files.delete(directory.resolve(first.single().fileName))

        val again = generate()

        assertEquals(expected = first, actual = again)
        assertEquals(expected = first, actual = publishedRows())
        assertEquals(expected = first.map { it.fileName }, actual = filesOnDisk())
    }

    @Test
    fun `a version published again with another content replaces its former file`() {
        import(BdpmCatalogueSource(directory = SAMPLE_FILES, updatedOn = null))
        val first = generate().single()

        val again = publishAgain(generatedAt = GENERATED_AT.plusSeconds(1))

        assertEquals(expected = first.version, actual = again.version)
        assertNotEquals(illegal = first.fileName, actual = again.fileName)
        assertEquals(expected = listOf(again), actual = publishedRows())
        assertEquals(expected = listOf(again.fileName), actual = filesOnDisk())
        assertEquals(expected = again.sha256.value, actual = sha256Of(directory.resolve(again.fileName)))
    }

    @Test
    fun `a version published again with the same content keeps its file`() {
        import(BdpmCatalogueSource(directory = SAMPLE_FILES, updatedOn = null))
        val first = generate().single()

        val again = publishAgain(generatedAt = GENERATED_AT)

        assertEquals(expected = first, actual = again)
        assertEquals(expected = listOf(first), actual = publishedRows())
        assertEquals(expected = listOf(first.fileName), actual = filesOnDisk())
        assertEquals(expected = first.sha256.value, actual = sha256Of(directory.resolve(first.fileName)))
    }

    @Test
    fun `a new file that cannot be put in place leaves the former file and its row`() {
        import(BdpmCatalogueSource(directory = SAMPLE_FILES, updatedOn = null))
        val first = generate().single()
        val lost = CatalogFileDraft(
            file = first.copy(sha256 = Sha256("c".repeat(64))),
            path = directory.resolve("lost.db.gz.part"),
        )

        assertFailsWith<NoSuchFileException> { runBlocking { filesRepository.publish(lost) } }

        assertEquals(expected = listOf(first), actual = publishedRows())
        assertEquals(expected = listOf(first.fileName), actual = filesOnDisk())
    }

    @Test
    fun `a file deleted from the disk is replaced by the next unchanged import`() {
        val source = BdpmCatalogueSource(directory = SAMPLE_FILES, updatedOn = null)
        import(source)
        Files.delete(directory.resolve(generate().single().fileName))
        import(source)

        val again = generate()

        assertEquals(expected = listOf(2L), actual = again.map { it.version.value })
        assertEquals(expected = again, actual = publishedRows())
        assertEquals(expected = again.map { it.fileName }, actual = filesOnDisk())
    }

    @Test
    fun `a new date of the source only updates the date of the last version`() {
        val source = BdpmCatalogueSource(directory = SAMPLE_FILES, updatedOn = null)
        import(DatedCatalogueSource(source, SOURCE_DATE))
        val first = generate().single()
        val newDate = SOURCE_DATE.plusDays(1)
        import(DatedCatalogueSource(source, newDate))

        val second = generate()

        assertEquals(expected = emptyList(), actual = second)
        assertEquals(expected = listOf(first.copy(sourceUpdatedOn = newDate)), actual = publishedRows())
        assertEquals(expected = listOf(first.fileName), actual = filesOnDisk())
    }

    @Test
    fun `a refresh of the same files with a new date updates the date of the import and of the last version`() {
        val first = refresh(updatedOn = SOURCE_DATE)
        val newDate = SOURCE_DATE.plusDays(1)

        val second = refresh(updatedOn = newDate)

        val firstFile = (first as CatalogRefresh.Imported).publishedFiles.single()
        assertEquals(expected = CatalogRefresh.Unchanged(publishedFiles = emptyList()), actual = second)
        assertEquals(
            expected = listOf(newDate),
            actual = transaction { CatalogImportTable.selectAll().map { it[CatalogImportTable.sourceUpdatedOn] } },
        )
        assertEquals(expected = listOf(firstFile.copy(sourceUpdatedOn = newDate)), actual = publishedRows())
    }

    @Test
    fun `the 4th version deletes the 1st`() {
        (1..4).forEach { version ->
            import(InMemoryCatalogueSource(products = listOf(product(cisCode = CIS, name = "MÉDICAMENT v$version"))))
            generate()
        }

        val kept = publishedRows()
        assertEquals(expected = listOf(4L, 3L, 2L), actual = kept.map { it.version.value })
        assertEquals(expected = kept.map { it.fileName }.sorted(), actual = filesOnDisk())
    }

    @Test
    fun `nothing is published before the first successful import`() {
        assertEquals(expected = emptyList(), actual = generate())
        assertEquals(expected = emptyList(), actual = directory.listDirectoryEntries())
    }

    private fun import(source: CatalogueSource) {
        runBlocking { importCatalog(source) }
    }

    private fun generate(): List<CatalogFile> = runBlocking { generateCatalogFiles()() }

    private fun generateCatalogFiles() =
        GenerateCatalogFiles(builder = builder(GENERATED_AT), filesRepository = filesRepository)

    private fun builder(generatedAt: Instant) =
        SqliteCatalogFileBuilder(IntegrationDatabase.database, directory, Clock.fixed(generatedAt, ZoneOffset.UTC))

    // The file holds the date of its generation: a new date gives another content under the same version
    private fun publishAgain(generatedAt: Instant): CatalogFile = runBlocking {
        filesRepository.publish(checkNotNull(builder(generatedAt).build(CatalogFileName.CATALOG)))
    }

    private fun filesOnDisk(): List<String> = directory.listDirectoryEntries().map { it.name }.sorted()

    // The sample files, fetched with the given date: what the automatic refresh does, without the network
    private fun refresh(updatedOn: LocalDate): CatalogRefresh {
        val refresh = RefreshCatalog(
            fetcher = SampleFetcher(updatedOn),
            catalogImport = importRepository,
            importCatalog = importCatalog,
            generateCatalogFiles = generateCatalogFiles(),
        )
        return runBlocking { refresh() }
    }

    private fun publishedRows(): List<CatalogFile> = runBlocking {
        filesRepository.published(CatalogFileName.CATALOG)
    }.also { files ->
        assertEquals(
            expected = files.size.toLong(),
            actual = transaction { CatalogFileTable.selectAll().count() },
        )
    }

    private class SampleFetcher(private val updatedOn: LocalDate) : CatalogueSourceFetcher {
        override suspend fun <T> withSource(block: suspend (CatalogueSource) -> T): T =
            block(BdpmCatalogueSource(directory = SAMPLE_FILES, updatedOn = updatedOn))
    }

    private class SqliteFile(private val connection: Connection) {
        fun rows(sql: String): List<List<Any?>> = connection.createStatement().use { statement ->
            statement.executeQuery(sql).use { result ->
                generateSequence { result.takeIf { it.next() } }
                    .map { row -> (1..row.metaData.columnCount).map(row::getObject) }
                    .toList()
            }
        }

        fun columns(): Map<String, List<String>> =
            rows("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name")
                .map { checkNotNull(it.single()).toString() }
                .associateWith { table -> rows("PRAGMA table_info($table)").map { checkNotNull(it[1]).toString() } }
    }

    private fun withSqlite(gzipped: Path, block: SqliteFile.() -> Unit) {
        val database = directory.resolve("opened.db")
        GZIPInputStream(Files.newInputStream(gzipped)).use { Files.copy(it, database) }
        try {
            DriverManager.getConnection("jdbc:sqlite:$database").use { SqliteFile(it).block() }
        } finally {
            Files.delete(database)
        }
    }

    private fun sha256Of(path: Path): String =
        HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)))

    // A valid CIP13 for each index: 34009300000 then two digits
    private fun cip13(index: Int) = "34009300000%02d".format(Locale.ROOT, index)

    private companion object {
        const val HUMIRA = "60234100"
        const val SAMPLE_WITHOUT_ATC = "62000002"
        const val CIS = "60000001"
        val SOURCE_DATE: LocalDate = LocalDate.of(2026, 11, 27)
        val GENERATED_AT: Instant = Instant.parse("2026-12-18T03:00:00Z")

        // docs/api-catalog.md, « Fichiers publiés »: the same column names repeat across tables, as in the document
        @Suppress("StringLiteralDuplication")
        val PUBLISHED_COLUMNS = mapOf(
            "atc_class" to listOf("atc_prefix", "label", "is_biotherapy"),
            "catalog_info" to listOf("name", "format", "version", "source_updated_on", "generated_at"),
            "generic_group_member" to listOf("group_code", "cis_code", "generic_type"),
            "medicinal_product" to listOf(
                "cis_code", "name", "pharmaceutical_form", "administration_routes", "authorization_status",
                "marketing_status", "withdrawn_at", "hospital_only", "prescription_only",
            ),
            "product_atc" to listOf("cis_code", "atc_code"),
            "product_presentation" to listOf(
                "cip13",
                "cis_code",
                "label",
                "marketing_status",
                "reimbursement_rate_percent",
                "price_with_fees_eur",
            ),
            "product_substance" to listOf("cis_code", "substance_code", "nature"),
            "substance" to listOf("substance_code", "name"),
        )
    }
}
