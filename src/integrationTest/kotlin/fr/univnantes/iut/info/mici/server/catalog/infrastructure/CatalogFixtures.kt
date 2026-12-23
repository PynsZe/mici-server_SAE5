package fr.univnantes.iut.info.mici.server.catalog.infrastructure

import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.insert
import java.math.BigDecimal
import java.sql.ResultSet
import java.time.LocalDate
import java.time.OffsetDateTime

// Valid rows by default: a test changes one argument to check the constraint that guards it.
// Every function must be called inside a transaction (IntegrationDatabase.transaction { ... }).

internal fun insertImport(
    source: String = "BDPM",
    status: String = "running",
    finishedAt: OffsetDateTime? = null,
    sourceFingerprint: String? = null,
    sourceUpdatedOn: LocalDate? = null,
): Long = CatalogImportTable.insert { row ->
    row[sourceCol] = source
    row[CatalogImportTable.status] = status
    row[CatalogImportTable.finishedAt] = finishedAt
    row[CatalogImportTable.sourceFingerprint] = sourceFingerprint
    row[CatalogImportTable.sourceUpdatedOn] = sourceUpdatedOn
}[CatalogImportTable.id]

internal fun insertSubstance(code: String = "1234", name: String = "PARACÉTAMOL"): Long = SubstanceTable.insert { row ->
    row[substanceCode] = code
    row[SubstanceTable.name] = name
}[SubstanceTable.id]

internal fun insertProduct(
    importId: Long,
    cisCode: String = "60000001",
    name: String = "DOLIPRANE 500 mg, comprimé",
    authorizationStatus: String = "active",
    marketingStatus: String = "marketed",
): Long = MedicinalProductTable.insert { row ->
    row[MedicinalProductTable.cisCode] = cisCode
    row[MedicinalProductTable.name] = name
    row[MedicinalProductTable.authorizationStatus] = authorizationStatus
    row[MedicinalProductTable.marketingStatus] = marketingStatus
    row[lastSeenImportId] = importId
}[MedicinalProductTable.id]

internal data class Presentation(
    val cip13: String = "3400930000001",
    val cip7: String? = "3000001",
    val label: String = "plaquette de 16 comprimés",
    val marketingStatus: String = "declared",
    val reimbursementRatePercent: Short? = 65,
    val price: BigDecimal? = "1.16".toBigDecimal(),
    val priceWithFees: BigDecimal? = "2.18".toBigDecimal(),
    val dispensingFee: BigDecimal? = "1.02".toBigDecimal(),
)

internal fun insertPresentation(productId: Long, importId: Long, presentation: Presentation = Presentation()): Long =
    ProductPresentationTable.insert { row ->
        row[ProductPresentationTable.productId] = productId
        row[cip13] = presentation.cip13
        row[cip7] = presentation.cip7
        row[label] = presentation.label
        row[marketingStatus] = presentation.marketingStatus
        row[reimbursementRatePercent] = presentation.reimbursementRatePercent
        row[priceEur] = presentation.price
        row[priceWithFeesEur] = presentation.priceWithFees
        row[dispensingFeeEur] = presentation.dispensingFee
        row[lastSeenImportId] = importId
    }[ProductPresentationTable.id]

internal fun insertProductSubstance(
    productId: Long,
    substanceId: Long,
    nature: String = "SA",
    linkNumber: Short = 1,
): Long = ProductSubstanceTable.insert { row ->
    row[ProductSubstanceTable.productId] = productId
    row[ProductSubstanceTable.substanceId] = substanceId
    row[pharmaceuticalElement] = "comprimé"
    row[ProductSubstanceTable.nature] = nature
    row[dosage] = "500 mg"
    row[ProductSubstanceTable.linkNumber] = linkNumber
}[ProductSubstanceTable.id]

internal fun insertExcipient(name: String = "amidon de maïs"): Long =
    ExcipientTable.insert { row -> row[ExcipientTable.name] = name }[ExcipientTable.id]

internal fun insertProductExcipient(productId: Long, excipientId: Long) {
    ProductExcipientTable.insert { row ->
        row[ProductExcipientTable.productId] = productId
        row[ProductExcipientTable.excipientId] = excipientId
    }
}

internal fun insertGenericGroup(code: String = "1", label: String = "PARACETAMOL 500 mg"): Long =
    GenericGroupTable.insert { row ->
        row[groupCode] = code
        row[GenericGroupTable.label] = label
    }[GenericGroupTable.id]

internal fun insertGenericGroupMember(groupId: Long, productId: Long, genericType: Short = 0) {
    GenericGroupMemberTable.insert { row ->
        row[GenericGroupMemberTable.groupId] = groupId
        row[GenericGroupMemberTable.productId] = productId
        row[GenericGroupMemberTable.genericType] = genericType
    }
}

internal fun insertProductAtc(productId: Long, atcCode: String = "N02BE01") {
    ProductAtcTable.insert { row ->
        row[ProductAtcTable.productId] = productId
        row[ProductAtcTable.atcCode] = atcCode
    }
}

internal fun insertDispensingCondition(productId: Long, label: String = "liste I") {
    DispensingConditionTable.insert { row ->
        row[DispensingConditionTable.productId] = productId
        row[DispensingConditionTable.label] = label
    }
}

internal fun insertProductDispensing(productId: Long, hospitalOnly: Boolean = false) {
    ProductDispensingTable.insert { row ->
        row[ProductDispensingTable.productId] = productId
        row[ProductDispensingTable.hospitalOnly] = hospitalOnly
        row[ProductDispensingTable.prescriptionOnly] = true
    }
}

internal fun insertAtcClass(prefix: String = "C10AA", label: String = "Statine") {
    AtcClassTable.insert { row ->
        row[atcPrefix] = prefix
        row[AtcClassTable.label] = label
    }
}

internal fun insertInteraction(
    substances: Pair<Long, Long>,
    severity: String = "precaution",
    description: String = "Risque majoré d'effets indésirables",
    source: String = "ANSM",
): Long = InteractionTable.insert { row ->
    row[substanceAId] = substances.first
    row[substanceBId] = substances.second
    row[InteractionTable.severity] = severity
    row[InteractionTable.description] = description
    row[sourceCol] = source
}[InteractionTable.id]

internal fun insertCatalogFile(
    importId: Long,
    name: String = "catalog",
    sizeBytes: Long = 1_260_000,
    sha256: String = "a".repeat(64),
    contentFingerprint: String = "b".repeat(64),
) {
    CatalogFileTable.insert { row ->
        row[CatalogFileTable.name] = name
        row[version] = importId
        row[CatalogFileTable.sizeBytes] = sizeBytes
        row[CatalogFileTable.sha256] = sha256
        row[CatalogFileTable.contentFingerprint] = contentFingerprint
        row[generatedAt] = OffsetDateTime.parse("2026-12-18T03:00:00Z")
    }
}

// Every row of a raw SQL query, read by transform
internal fun <T> JdbcTransaction.rows(sql: String, transform: (ResultSet) -> T): List<T> = exec(sql) { resultSet ->
    generateSequence { resultSet.takeIf { it.next() }?.let(transform) }.toList()
}.orEmpty()
