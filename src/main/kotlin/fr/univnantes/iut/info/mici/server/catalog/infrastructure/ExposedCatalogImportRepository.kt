package fr.univnantes.iut.info.mici.server.catalog.infrastructure

import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.CatalogImportRepository
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportId
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportSummary
import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSource
import fr.univnantes.iut.info.mici.server.shared.infrastructure.query
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.javatime.CurrentTimestampWithTimeZone
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update
import java.time.LocalDate

/**
 * Imports of the catalog stored in PostgreSQL, in the tables of V001.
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

    override suspend fun succeed(importId: ImportId, sourceUpdatedOn: LocalDate?) {
        finish(importId = importId, status = STATUS_SUCCEEDED, sourceUpdatedOn = sourceUpdatedOn, errorMessage = null)
    }

    override suspend fun fail(importId: ImportId, message: String) {
        finish(importId = importId, status = STATUS_FAILED, sourceUpdatedOn = null, errorMessage = message)
    }

    override suspend fun activeProductCount(): Int = database.query {
        MedicinalProductTable
            .selectAll()
            .where { MedicinalProductTable.withdrawnAt.isNull() }
            .count()
            .toInt()
    }

    private suspend fun finish(importId: ImportId, status: String, sourceUpdatedOn: LocalDate?, errorMessage: String?) {
        val updated = database.query {
            CatalogImportTable.update({
                CatalogImportTable.id eq importId.value
            }) { row ->
                // the first lambda is the WHERE and the second one is the SET
                row[CatalogImportTable.status] = status
                row[CatalogImportTable.sourceUpdatedOn] = sourceUpdatedOn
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
