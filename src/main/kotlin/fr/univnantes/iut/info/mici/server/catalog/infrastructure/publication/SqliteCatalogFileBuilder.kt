package fr.univnantes.iut.info.mici.server.catalog.infrastructure.publication

import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportId
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile.Companion.FILE_FORMAT
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileBuilder
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileDraft
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileName
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.Sha256
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.CatalogImportTable
import fr.univnantes.iut.info.mici.server.shared.infrastructure.query
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.selectAll
import java.nio.file.Files
import java.nio.file.Path
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.sql.Connection
import java.sql.DriverManager
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.HexFormat
import java.util.zip.GZIPOutputStream

/**
 * Builds the catalog files as gzipped SQLite databases (docs/api-catalog.md, « Fichiers publiés »), from the catalog of
 * the last successful import, read in one REPEATABLE READ transaction.
 *
 * @param database database that holds the catalog.
 * @param directory where the files are built: the folder of the published files, so that publishing them is a rename.
 * @param clock gives the generation date written in catalog_info.
 * @param ioDispatcher threads that delete the files, Dispatchers.IO by default.
 */
class SqliteCatalogFileBuilder(
    private val database: Database,
    private val directory: Path,
    private val clock: Clock = Clock.systemUTC(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : CatalogFileBuilder {

    // REPEATABLE READ: every query sees the same snapshot, even if another import commits during the build
    override suspend fun build(name: CatalogFileName): CatalogFileDraft? = database.query(
        isolation = Connection.TRANSACTION_REPEATABLE_READ,
    ) {
        lastSucceededImport()?.let { (version, sourceUpdatedOn) ->
            val info = FileInfo(
                name = name,
                version = version,
                sourceUpdatedOn = sourceUpdatedOn,
                generatedAt = clock.instant(),
            )
            write(info, tables = tablesOf(name))
        }
    }

    override suspend fun discard(draft: CatalogFileDraft) {
        withContext(ioDispatcher) { Files.deleteIfExists(draft.path) }
    }

    private fun JdbcTransaction.lastSucceededImport(): Pair<ImportId, LocalDate?>? = CatalogImportTable
        .selectAll()
        .where { CatalogImportTable.status eq STATUS_SUCCEEDED }
        .orderBy(CatalogImportTable.id, SortOrder.DESC)
        .limit(1)
        .singleOrNull()
        ?.let { ImportId(it[CatalogImportTable.id]) to it[CatalogImportTable.sourceUpdatedOn] }

    private fun tablesOf(name: CatalogFileName) = when (name) {
        CatalogFileName.CATALOG -> CATALOG_TABLES
    }

    // Fills a SQLite database next to the published files, then gzips it into a .part file; deletes both on failure
    private fun JdbcTransaction.write(info: FileInfo, tables: List<PublishedTable>): CatalogFileDraft {
        val database = Files.createTempFile(directory, ".${info.name.value}-", ".db")
        val gzipped = Files.createTempFile(directory, ".${info.name.value}-", ".db.gz.part")
        var isBuilt = false
        try {
            val contentFingerprint = DriverManager.getConnection("jdbc:sqlite:$database").use { sqlite ->
                fill(sqlite, info, tables)
            }
            val sha256 = gzip(source = database, target = gzipped)
            val file = CatalogFile(
                name = info.name,
                version = info.version,
                sizeBytes = Files.size(gzipped),
                sha256 = sha256,
                contentFingerprint = contentFingerprint,
                sourceUpdatedOn = info.sourceUpdatedOn,
                generatedAt = info.generatedAt,
            )
            isBuilt = true
            return CatalogFileDraft(file = file, path = gzipped)
        } finally {
            Files.deleteIfExists(database)
            if (!isBuilt) Files.deleteIfExists(gzipped)
        }
    }

    // Creates and fills the tables in one SQLite transaction, then compacts the file; returns the content fingerprint
    private fun JdbcTransaction.fill(sqlite: Connection, info: FileInfo, tables: List<PublishedTable>): Sha256 {
        val fingerprint = MessageDigest.getInstance(SHA_256)
        fingerprint.update("format $FILE_FORMAT".toByteArray())
        sqlite.createStatement().use { it.executeUpdate("PRAGMA user_version = $FILE_FORMAT") }
        sqlite.autoCommit = false
        insert(sqlite, CATALOG_INFO_DEFINITION, listOf(info.toRow()))
        tables.forEach { table ->
            val rows = table.rows(this)
            fingerprint.update(table.name, rows)
            insert(sqlite, table.definition, rows)
        }
        sqlite.commit()
        sqlite.autoCommit = true
        sqlite.createStatement().use { it.executeUpdate("VACUUM") }
        return Sha256(fingerprint.digest().toHex())
    }

    private fun insert(sqlite: Connection, definition: String, rows: List<List<Any?>>) {
        sqlite.createStatement().use { it.executeUpdate("CREATE TABLE $definition") }
        val columnCount = rows.firstOrNull()?.size ?: return
        val placeholders = List(columnCount) { "?" }.joinToString()
        sqlite.prepareStatement("INSERT INTO ${definition.substringBefore('(')} VALUES ($placeholders)").use { insert ->
            rows.forEach { row ->
                row.forEachIndexed { index, value -> insert.setObject(index + 1, value) }
                insert.addBatch()
            }
            insert.executeBatch()
        }
    }

    private fun gzip(source: Path, target: Path): Sha256 {
        val digest = MessageDigest.getInstance(SHA_256)
        DigestOutputStream(Files.newOutputStream(target), digest).use { hashed ->
            GZIPOutputStream(hashed).use { gzipped -> Files.copy(source, gzipped) }
        }
        return Sha256(digest.digest().toHex())
    }

    // The values of each row, in order, with separators that no value contains: two different contents never give
    // the same bytes
    private fun MessageDigest.update(tableName: String, rows: List<List<Any?>>) {
        update(TABLE_SEPARATOR)
        update(tableName.toByteArray())
        rows.forEach { row ->
            row.forEach { value ->
                if (value == null) {
                    update(NULL_MARKER)
                } else {
                    update(VALUE_MARKER)
                    update(value.toString().toByteArray())
                    update(VALUE_SEPARATOR)
                }
            }
            update(ROW_SEPARATOR)
        }
    }

    private fun ByteArray.toHex(): String = HexFormat.of().formatHex(this)

    private data class FileInfo(
        val name: CatalogFileName,
        val version: ImportId,
        val sourceUpdatedOn: LocalDate?,
        val generatedAt: Instant,
    ) {
        fun toRow() =
            listOf(name.value, FILE_FORMAT, version.value, sourceUpdatedOn?.toString(), generatedAt.toString())
    }

    private companion object {
        const val STATUS_SUCCEEDED = "succeeded"
        const val SHA_256 = "SHA-256"
        const val NULL_MARKER: Byte = 0x00
        const val VALUE_MARKER: Byte = 0x01
        const val TABLE_SEPARATOR: Byte = 0x1D
        const val ROW_SEPARATOR: Byte = 0x1E
        const val VALUE_SEPARATOR: Byte = 0x1F
    }
}
