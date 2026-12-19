package fr.univnantes.iut.info.mici.server.catalog.domain.publication

import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportId
import java.time.Instant
import java.time.LocalDate

// #41 étape 3 : fabrique de CatalogFile valides pour les tests du domaine
// A valid version of the catalog file, to change one property at a time in the tests
internal fun catalogFile(
    version: Long = 42,
    sizeBytes: Long = 1_260_000,
    contentFingerprint: String = "b".repeat(64),
) = CatalogFile(
    name = CatalogFileName.CATALOG,
    version = ImportId(version),
    sizeBytes = sizeBytes,
    sha256 = Sha256("a".repeat(64)),
    contentFingerprint = Sha256(contentFingerprint),
    sourceUpdatedOn = LocalDate.of(2026, 11, 20),
    generatedAt = Instant.parse("2026-12-18T03:00:00Z"),
)
