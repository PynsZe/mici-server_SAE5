// SQL column names repeat across tables (e.g. "product_id"): they are distinct
// columns, so extracting them into constants would make no sense.
@file:Suppress("StringLiteralDuplication")

package fr.univnantes.iut.info.mici.server.catalog.infrastructure

import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/**
 * Exposed mapping of the catalog tables (DSL only).
 *
 * The schema is owned by the Flyway migrations, so these objects declare no indexes,
 * no constraints and no created_at/updated_at (handled by DEFAULT now() and a trigger).
 * Exposed never creates these tables (no SchemaUtils.create).
 */

internal object CatalogImportTable : Table("catalog_import") {
    val id = long("id").autoIncrement()
    val sourceCol = text("source")
    val sourceUpdatedOn = date("source_updated_on").nullable()
    val status = text("status").default("running")
    val errorMessage = text("error_message").nullable()
    val startedAt = timestampWithTimeZone("started_at").databaseGenerated()
    val finishedAt = timestampWithTimeZone("finished_at").nullable()
    val sourceFingerprint = text("source_fingerprint").nullable()

    override val primaryKey = PrimaryKey(id)
}

internal object CatalogFileTable : Table("catalog_file") {
    val name = text("name")
    val version = reference("version", CatalogImportTable.id)
    val sizeBytes = long("size_bytes")
    val sha256 = text("sha256")
    val contentFingerprint = text("content_fingerprint")
    val sourceUpdatedOn = date("source_updated_on").nullable()
    val generatedAt = timestampWithTimeZone("generated_at")

    override val primaryKey = PrimaryKey(name, version)
}

internal object SubstanceTable : Table("substance") {
    val id = long("id").autoIncrement()
    val substanceCode = text("substance_code")
    val name = text("name")

    override val primaryKey = PrimaryKey(id)
}

internal object MedicinalProductTable : Table("medicinal_product") {
    val id = long("id").autoIncrement()
    val cisCode = text("cis_code")
    val name = text("name")
    val pharmaceuticalForm = text("pharmaceutical_form").nullable()
    val administrationRoutes = array<String>("administration_routes").default(emptyList())
    val authorizationStatus = text("authorization_status")
    val marketingStatus = text("marketing_status")
    val authorizationDate = date("authorization_date").nullable()
    val lastSeenImportId = reference("last_seen_import_id", CatalogImportTable.id)
    val withdrawnAt = timestampWithTimeZone("withdrawn_at").nullable()

    override val primaryKey = PrimaryKey(id)
}

internal object ProductPresentationTable : Table("product_presentation") {
    val id = long("id").autoIncrement()
    val productId = reference("product_id", MedicinalProductTable.id)
    val cip13 = text("cip13")
    val cip7 = text("cip7").nullable()
    val label = text("label")
    val marketingStatus = text("marketing_status")
    val reimbursementRatePercent = short("reimbursement_rate_percent").nullable()
    val priceEur = decimal("price_eur", precision = 10, scale = 2).nullable()
    val priceWithFeesEur = decimal("price_with_fees_eur", precision = 10, scale = 2).nullable()
    val dispensingFeeEur = decimal("dispensing_fee_eur", precision = 10, scale = 2).nullable()
    val lastSeenImportId = reference("last_seen_import_id", CatalogImportTable.id)
    val withdrawnAt = timestampWithTimeZone("withdrawn_at").nullable()

    override val primaryKey = PrimaryKey(id)
}

internal object ProductSubstanceTable : Table("product_substance") {
    val id = long("id").autoIncrement()
    val productId = reference("product_id", MedicinalProductTable.id)
    val substanceId = reference("substance_id", SubstanceTable.id)
    val pharmaceuticalElement = text("pharmaceutical_element")
    val nature = text("nature")
    val dosage = text("dosage").nullable()
    val dosageReference = text("dosage_reference").nullable()
    val linkNumber = short("link_number")

    override val primaryKey = PrimaryKey(id)
}

internal object ExcipientTable : Table("excipient") {
    val id = long("id").autoIncrement()
    val name = text("name")

    override val primaryKey = PrimaryKey(id)
}

internal object ProductExcipientTable : Table("product_excipient") {
    val productId = reference("product_id", MedicinalProductTable.id)
    val excipientId = reference("excipient_id", ExcipientTable.id)

    override val primaryKey = PrimaryKey(productId, excipientId)
}

internal object GenericGroupTable : Table("generic_group") {
    val id = long("id").autoIncrement()
    val groupCode = text("group_code")
    val label = text("label")

    override val primaryKey = PrimaryKey(id)
}

internal object GenericGroupMemberTable : Table("generic_group_member") {
    val groupId = reference("group_id", GenericGroupTable.id)
    val productId = reference("product_id", MedicinalProductTable.id)
    val genericType = short("generic_type")
    val sortOrder = integer("sort_order").nullable()

    override val primaryKey = PrimaryKey(groupId, productId)
}

internal object ProductAtcTable : Table("product_atc") {
    val productId = reference("product_id", MedicinalProductTable.id)
    val atcCode = text("atc_code")

    override val primaryKey = PrimaryKey(productId)
}

internal object AtcClassTable : Table("atc_class") {
    val atcPrefix = text("atc_prefix")
    val label = text("label")
    val biotherapy = bool("is_biotherapy")

    override val primaryKey = PrimaryKey(atcPrefix)
}

internal object DispensingConditionTable : Table("dispensing_condition") {
    val productId = reference("product_id", MedicinalProductTable.id)
    val label = text("label")

    override val primaryKey = PrimaryKey(productId, label)
}

internal object ProductDispensingTable : Table("product_dispensing") {
    val productId = reference("product_id", MedicinalProductTable.id)
    val hospitalOnly = bool("hospital_only")
    val prescriptionOnly = bool("prescription_only")

    override val primaryKey = PrimaryKey(productId)
}

internal object InteractionTable : Table("interaction") {
    val id = long("id").autoIncrement()
    val substanceAId = reference("substance_a_id", SubstanceTable.id)
    val substanceBId = reference("substance_b_id", SubstanceTable.id)
    val severity = text("severity")
    val description = text("description")
    val sourceCol = text("source")
    val sourceRef = text("source_ref").nullable()

    override val primaryKey = PrimaryKey(id)
}
