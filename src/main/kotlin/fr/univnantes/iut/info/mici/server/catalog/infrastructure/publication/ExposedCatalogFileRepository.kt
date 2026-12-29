package fr.univnantes.iut.info.mici.server.catalog.infrastructure.publication

import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportId
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileDraft
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileName
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileRepository
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.Sha256
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.CatalogFileTable
import fr.univnantes.iut.info.mici.server.shared.infrastructure.query
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update
import org.jetbrains.exposed.v1.jdbc.upsert
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Published versions of the catalog files: the files lie in a folder, their list in the table catalog_file.
 *
 * @param database database that holds the list.
 * @param directory folder of the published files (CATALOG_FILES_DIR), on the same disk as the files built.
 * @param ioDispatcher threads that check and delete the files, Dispatchers.IO by default.
 */
class ExposedCatalogFileRepository(
    private val database: Database,
    private val directory: Path,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : CatalogFileRepository {

    override suspend fun published(name: CatalogFileName): List<CatalogFile> = database.query {
        CatalogFileTable
            .selectAll()
            .where { CatalogFileTable.name eq name.value }
            .orderBy(CatalogFileTable.version, SortOrder.DESC)
            .map { it.toCatalogFile() }
    }

    override suspend fun publish(draft: CatalogFileDraft): CatalogFile {
        val file = draft.file
        // The row is visible once committed, after the whole file is in place: the list never names a partial file.
        // If the move fails, the row is rolled back. The same version is replaced when its file is published again.
        val former = database.query {
            val replaced = CatalogFileTable
                .selectAll()
                .where { sameVersionAs(file) }
                .singleOrNull()
                ?.toCatalogFile()
            CatalogFileTable.upsert { row ->
                row[name] = file.name.value
                row[version] = file.version.value
                row[sizeBytes] = file.sizeBytes
                row[sha256] = file.sha256.value
                row[contentFingerprint] = file.contentFingerprint.value
                row[sourceUpdatedOn] = file.sourceUpdatedOn
                row[generatedAt] = file.generatedAt.atOffset(ZoneOffset.UTC)
            }
            Files.move(
                draft.path,
                pathOf(file),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
            replaced
        }
        // Once the new file is listed. The same content has the same name: that file is the one just published.
        if (former != null && former.fileName != file.fileName) deleteFileOf(former)
        return file
    }

    override suspend fun remove(file: CatalogFile) {
        // Leaves the list first: a version being deleted is never offered to a phone
        database.query {
            CatalogFileTable.deleteWhere { sameVersionAs(file) }
        }
        deleteFileOf(file)
    }

    override suspend fun updateSourceDate(file: CatalogFile, sourceUpdatedOn: LocalDate?) {
        database.query {
            CatalogFileTable.update({ sameVersionAs(file) }) { row ->
                row[CatalogFileTable.sourceUpdatedOn] = sourceUpdatedOn
            }
        }
    }

    override suspend fun isAvailable(file: CatalogFile): Boolean =
        withContext(ioDispatcher) { Files.isRegularFile(pathOf(file)) }

    override fun pathOf(file: CatalogFile): Path = directory.resolve(file.fileName)

    private suspend fun deleteFileOf(file: CatalogFile) {
        withContext(ioDispatcher) { Files.deleteIfExists(pathOf(file)) }
    }

    private fun sameVersionAs(file: CatalogFile): Op<Boolean> =
        CatalogFileTable.name.eq(file.name.value) and CatalogFileTable.version.eq(file.version.value)

    private fun ResultRow.toCatalogFile() = CatalogFile(
        name = CatalogFileName.entries.single { it.value == this[CatalogFileTable.name] },
        version = ImportId(this[CatalogFileTable.version]),
        sizeBytes = this[CatalogFileTable.sizeBytes],
        sha256 = Sha256(this[CatalogFileTable.sha256]),
        contentFingerprint = Sha256(this[CatalogFileTable.contentFingerprint]),
        sourceUpdatedOn = this[CatalogFileTable.sourceUpdatedOn],
        generatedAt = this[CatalogFileTable.generatedAt].toInstant(),
    )
}
