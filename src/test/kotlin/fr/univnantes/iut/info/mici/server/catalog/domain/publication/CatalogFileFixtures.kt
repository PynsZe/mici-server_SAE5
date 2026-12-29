package fr.univnantes.iut.info.mici.server.catalog.domain.publication

import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportId
import java.time.Instant
import java.time.LocalDate

// A valid version of the catalog file, to change one property at a time in the tests
internal fun catalogFile(
    version: Long = 42,
    sizeBytes: Long = 1_260_000,
    sha256: String = "a".repeat(64),
    contentFingerprint: String = "b".repeat(64),
    sourceUpdatedOn: LocalDate? = LocalDate.of(2026, 11, 20),
) = CatalogFile(
    name = CatalogFileName.CATALOG,
    version = ImportId(version),
    sizeBytes = sizeBytes,
    sha256 = Sha256(sha256),
    contentFingerprint = Sha256(contentFingerprint),
    sourceUpdatedOn = sourceUpdatedOn,
    generatedAt = Instant.parse("2026-12-18T03:00:00Z"),
)
