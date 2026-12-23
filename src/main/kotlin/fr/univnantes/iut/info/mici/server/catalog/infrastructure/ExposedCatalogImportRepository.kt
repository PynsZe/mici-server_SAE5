package fr.univnantes.iut.info.mici.server.catalog.infrastructure

import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.CatalogImportRepository
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportId
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportSummary
import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSource
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceFingerprint
import fr.univnantes.iut.info.mici.server.shared.infrastructure.query
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.javatime.CurrentTimestampWithTimeZone
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update
import java.time.LocalDate

/**
 * Imports of the catalog stored in PostgreSQL, in the tables of the Flyway migrations.
 *
 * @param database database that holds the catalog.
 */
class ExposedCatalogImportRepository(private val database: Database) : CatalogImportRepository {

    override suspend fun start(source: String): ImportId = database.query {
        ImportId(CatalogImportTable.insert { row -> row[sourceCol] = source }[CatalogImportTable.id])
    }

    override suspend fun store(importId: ImportId, source: CatalogueSource): ImportSummary = database.query {
        CatalogWriter(importId = importId.value).write(source)
    }

    override suspend fun succeed(importId: ImportId, sourceUpdatedOn: LocalDate?, fingerprint: SourceFingerprint) {
        // This import is still running: the last successful one is the one before it
        val knownDate = sourceUpdatedOn ?: database.query { lastSucceeded()?.get(CatalogImportTable.sourceUpdatedOn) }
        finish(
            importId = importId,
            status = STATUS_SUCCEEDED,
            sourceUpdatedOn = knownDate,
            fingerprint = fingerprint,
            errorMessage = null,
        )
    }

    override suspend fun fail(importId: ImportId, message: String) {
        finish(
            importId = importId,
            status = STATUS_FAILED,
            sourceUpdatedOn = null,
            fingerprint = null,
            errorMessage = message,
        )
    }

    override suspend fun activeProductCount(): Int = database.query {
        MedicinalProductTable
            .selectAll()
            .where { MedicinalProductTable.withdrawnAt.isNull() }
            .count()
            .toInt()
    }

    override suspend fun lastSucceededFingerprint(): SourceFingerprint? = database.query {
        lastSucceeded()?.get(CatalogImportTable.sourceFingerprint)?.let(::SourceFingerprint)
    }

    override suspend fun updateLastSucceededSourceDate(sourceUpdatedOn: LocalDate) {
        database.query {
            val last = lastSucceeded()

            // Same date: no update, so that updated_at keeps the day the date really changed
            if (last != null && last[CatalogImportTable.sourceUpdatedOn] != sourceUpdatedOn) {
                CatalogImportTable.update({ CatalogImportTable.id eq last[CatalogImportTable.id] }) { row ->
                    row[CatalogImportTable.sourceUpdatedOn] = sourceUpdatedOn
                }
            }
        }
    }

    // The identifiers grow with each import, and two imports never run at once: the highest one is the last.
    // To call inside a transaction.
    private fun lastSucceeded(): ResultRow? = CatalogImportTable
        .select(CatalogImportTable.id, CatalogImportTable.sourceUpdatedOn, CatalogImportTable.sourceFingerprint)
        .where { CatalogImportTable.status eq STATUS_SUCCEEDED }
        .orderBy(CatalogImportTable.id, SortOrder.DESC)
        .limit(1)
        .singleOrNull()

    private suspend fun finish(
        importId: ImportId,
        status: String,
        sourceUpdatedOn: LocalDate?,
        fingerprint: SourceFingerprint?,
        errorMessage: String?,
    ) {
        val updated = database.query {
            CatalogImportTable.update({
                CatalogImportTable.id eq importId.value
            }) { row ->
                row[CatalogImportTable.status] = status
                row[CatalogImportTable.sourceUpdatedOn] = sourceUpdatedOn
                row[CatalogImportTable.sourceFingerprint] = fingerprint?.value
                row[CatalogImportTable.errorMessage] = errorMessage
                row[finishedAt] = CurrentTimestampWithTimeZone
            }
        }
        check(updated == 1) { "No catalog import ${importId.value}" }
    }

    private companion object {
        const val STATUS_SUCCEEDED = "succeeded"
        const val STATUS_FAILED = "failed"
    }
}
