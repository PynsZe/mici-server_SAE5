package fr.univnantes.iut.info.mici.server.catalog.infrastructure

import fr.univnantes.iut.info.mici.server.catalog.domain.Dispensing
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportSummary
import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSource
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceComposition
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceDispensingCondition
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceGenericGroupMember
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourcePresentation
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceProduct
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceProductAtc
import org.jetbrains.exposed.v1.core.BooleanColumnType
import org.jetbrains.exposed.v1.core.CustomFunction
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inSubQuery
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.longParam
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.javatime.CurrentTimestampWithTimeZone
import org.jetbrains.exposed.v1.jdbc.Query
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.batchUpsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.update
import org.slf4j.LoggerFactory

/**
 * Writes what a source publishes into the catalog tables, for one import. Every function must run inside the one
 * transaction of [ExposedCatalogImportRepository.store]: if a step throws, nothing is kept.
 *
 * Lines that name a CIS code the source does not publish in its products are skipped and logged: the database cannot
 * link them to a medicinal product.
 */
internal class CatalogWriter(private val importId: Long) {

    fun write(source: CatalogueSource): ImportSummary {
        lockImports()
        val substances = writeSubstances(source.compositions())
        val products = writeProducts(source.products())
        val presentationCount = writePresentations(source.presentations(), products)
        writeCompositions(source.compositions(), products, substances)
        writeGenericGroups(source.genericGroupMembers(), products)
        writeAtcCodes(source.productAtcCodes(), products)
        writeDispensingConditions(source.dispensingConditions(), products)
        return ImportSummary(
            importedProductCount = products.size,
            importedPresentationCount = presentationCount,
            newlyWithdrawnCount = markWithdrawals(),
        )
    }

    // The lock is released with the transaction: a second import fails at once instead of waiting for the first one
    private fun lockImports() {
        val lock = CustomFunction(ADVISORY_LOCK, BooleanColumnType(), longParam(IMPORT_LOCK_KEY))
        val isAcquired = Table.Dual.select(lock).single()[lock] // Dual: a SELECT without a table
        check(isAcquired) { "Another catalog import is running" }
    }

    // Substance code -> id of every substance of the source
    private fun writeSubstances(compositions: Sequence<SourceComposition>): Map<String, Long> {
        val nameCounts = mutableMapOf<String, MutableMap<String, Int>>()
        compositions.forEach { line ->
            nameCounts.getOrPut(line.substanceCode) { mutableMapOf() }.merge(line.substanceName, 1, Int::plus)
        }
        val names = nameCounts.mapValues { (_, counts) -> preferredSubstanceName(counts) }
        SubstanceTable.batchUpsert(
            names.entries,
            SubstanceTable.substanceCode,
            shouldReturnGeneratedValues = false,
        ) { (code, name) ->
            this[SubstanceTable.substanceCode] = code
            this[SubstanceTable.name] = name
        }
        return SubstanceTable
            .select(SubstanceTable.id, SubstanceTable.substanceCode)
            .associate { row -> row[SubstanceTable.substanceCode] to row[SubstanceTable.id] }
            .filterKeys { it in names }
    }

    // CIS code -> id of every medicinal product of the source
    private fun writeProducts(products: Sequence<SourceProduct>): Map<String, Long> {
        MedicinalProductTable.batchUpsert(
            products,
            MedicinalProductTable.cisCode,
            shouldReturnGeneratedValues = false,
        ) { product ->
            this[MedicinalProductTable.cisCode] = product.cisCode.value
            this[MedicinalProductTable.name] = product.name
            this[MedicinalProductTable.pharmaceuticalForm] = product.pharmaceuticalForm
            this[MedicinalProductTable.administrationRoutes] = product.administrationRoutes
            this[MedicinalProductTable.authorizationStatus] = product.authorizationStatus.code
            this[MedicinalProductTable.marketingStatus] = product.marketingStatus.code
            this[MedicinalProductTable.authorizationDate] = product.authorizationDate
            this[MedicinalProductTable.lastSeenImportId] = importId
            this[MedicinalProductTable.withdrawnAt] = null
        }
        return MedicinalProductTable
            .select(MedicinalProductTable.id, MedicinalProductTable.cisCode)
            .where { MedicinalProductTable.lastSeenImportId eq importId }
            .associate { row -> row[MedicinalProductTable.cisCode] to row[MedicinalProductTable.id] }
    }

    private fun writePresentations(presentations: Sequence<SourcePresentation>, products: Map<String, Long>): Int {
        val (known, unknown) = presentations.partition { it.cisCode.value in products }
        warnSkipped(importId = importId, what = "presentations", cisCodes = unknown.map { it.cisCode.value })
        ProductPresentationTable.batchUpsert(
            known,
            ProductPresentationTable.cip13,
            shouldReturnGeneratedValues = false,
        ) { presentation ->
            this[ProductPresentationTable.productId] = products.getValue(presentation.cisCode.value)
            this[ProductPresentationTable.cip13] = presentation.cip13.value
            this[ProductPresentationTable.cip7] = presentation.cip7
            this[ProductPresentationTable.label] = presentation.label
            this[ProductPresentationTable.marketingStatus] = presentation.marketingStatus.code
            this[ProductPresentationTable.reimbursementRatePercent] = presentation.reimbursementRatePercent?.toShort()
            this[ProductPresentationTable.priceEur] = presentation.priceEur
            this[ProductPresentationTable.priceWithFeesEur] = presentation.priceWithFeesEur
            this[ProductPresentationTable.dispensingFeeEur] = presentation.dispensingFeeEur
            this[ProductPresentationTable.lastSeenImportId] = importId
            this[ProductPresentationTable.withdrawnAt] = null
        }
        return known.size
    }

    // Replaced as a whole: a composition line has no identifier of its own in the source
    private fun writeCompositions(
        compositions: Sequence<SourceComposition>,
        products: Map<String, Long>,
        substances: Map<String, Long>,
    ) {
        ProductSubstanceTable.deleteWhere { productId inSubQuery productIdsOfThisImport() }
        val (known, unknown) = compositions.partition { it.cisCode.value in products }
        warnSkipped(importId = importId, what = "composition lines", cisCodes = unknown.map { it.cisCode.value })
        ProductSubstanceTable.batchInsert(known, shouldReturnGeneratedValues = false) { line ->
            this[ProductSubstanceTable.productId] = products.getValue(line.cisCode.value)
            this[ProductSubstanceTable.substanceId] = substances.getValue(line.substanceCode)
            this[ProductSubstanceTable.pharmaceuticalElement] = line.pharmaceuticalElement
            this[ProductSubstanceTable.nature] = line.nature.code
            this[ProductSubstanceTable.dosage] = line.dosage
            this[ProductSubstanceTable.dosageReference] = line.dosageReference
            this[ProductSubstanceTable.linkNumber] = line.linkNumber.toShort()
        }
    }

    // Every group is kept, even with no known member, so that a group stays found by its code; members are replaced
    private fun writeGenericGroups(members: Sequence<SourceGenericGroupMember>, products: Map<String, Long>) {
        val lines = members.toList()
        val labels = lines.associate { it.groupCode to it.groupLabel }
        GenericGroupTable.batchUpsert(
            labels.entries,
            GenericGroupTable.groupCode,
            shouldReturnGeneratedValues = false,
        ) { (code, label) ->
            this[GenericGroupTable.groupCode] = code
            this[GenericGroupTable.label] = label
        }
        val groups = GenericGroupTable
            .select(GenericGroupTable.id, GenericGroupTable.groupCode)
            .associate { row -> row[GenericGroupTable.groupCode] to row[GenericGroupTable.id] }

        GenericGroupMemberTable.deleteWhere { productId inSubQuery productIdsOfThisImport() }
        val (known, unknown) = lines.partition { it.cisCode.value in products }
        warnSkipped(importId = importId, what = "generic group members", cisCodes = unknown.map { it.cisCode.value })
        GenericGroupMemberTable.batchInsert(known, shouldReturnGeneratedValues = false) { member ->
            this[GenericGroupMemberTable.groupId] = groups.getValue(member.groupCode)
            this[GenericGroupMemberTable.productId] = products.getValue(member.cisCode.value)
            this[GenericGroupMemberTable.genericType] = member.genericType.toShort()
            this[GenericGroupMemberTable.sortOrder] = member.sortOrder
        }
    }

    // Replaced as a whole, like the composition: a product the source no longer classifies loses its code
    private fun writeAtcCodes(atcCodes: Sequence<SourceProductAtc>, products: Map<String, Long>) {
        ProductAtcTable.deleteWhere { productId inSubQuery productIdsOfThisImport() }
        val (known, unknown) = atcCodes.partition { it.cisCode.value in products }
        warnSkipped(importId = importId, what = "ATC codes", cisCodes = unknown.map { it.cisCode.value })
        ProductAtcTable.batchInsert(known, shouldReturnGeneratedValues = false) { line ->
            this[ProductAtcTable.productId] = products.getValue(line.cisCode.value)
            this[ProductAtcTable.atcCode] = line.atcCode.value
        }
    }

    // Replaced as a whole, like the ATC codes; a line the source repeats is kept once. The dispensing deduced from the
    // conditions is stored with them: the phone never gets the conditions themselves
    private fun writeDispensingConditions(
        conditions: Sequence<SourceDispensingCondition>,
        products: Map<String, Long>,
    ) {
        DispensingConditionTable.deleteWhere { productId inSubQuery productIdsOfThisImport() }
        ProductDispensingTable.deleteWhere { productId inSubQuery productIdsOfThisImport() }
        val (known, unknown) = conditions.distinct().partition { it.cisCode.value in products }
        warnSkipped(importId = importId, what = "dispensing conditions", cisCodes = unknown.map { it.cisCode.value })
        warnUnknownConditions(importId = importId, conditions = known)
        DispensingConditionTable.batchInsert(known, shouldReturnGeneratedValues = false) { condition ->
            this[DispensingConditionTable.productId] = products.getValue(condition.cisCode.value)
            this[DispensingConditionTable.label] = condition.label
        }
        val conditionsByProduct = known.groupBy(
            keySelector = { products.getValue(it.cisCode.value) },
            valueTransform = SourceDispensingCondition::label,
        )
        ProductDispensingTable.batchInsert(conditionsByProduct.entries, shouldReturnGeneratedValues = false) { entry ->
            val dispensing = Dispensing.fromConditions(entry.value)
            this[ProductDispensingTable.productId] = entry.key
            this[ProductDispensingTable.hospitalOnly] = dispensing.isHospitalOnly
            this[ProductDispensingTable.prescriptionOnly] = dispensing.isPrescriptionOnly
        }
    }

    // What an earlier import saw and this one did not; already withdrawn lines keep the date they were first missed
    private fun markWithdrawals(): Int {
        val products = MedicinalProductTable.update({
            MedicinalProductTable.lastSeenImportId neq importId and MedicinalProductTable.withdrawnAt.isNull()
        }) { row -> row[withdrawnAt] = CurrentTimestampWithTimeZone }
        val presentations = ProductPresentationTable.update({
            ProductPresentationTable.lastSeenImportId neq importId and ProductPresentationTable.withdrawnAt.isNull()
        }) { row -> row[withdrawnAt] = CurrentTimestampWithTimeZone }
        return products + presentations
    }

    private fun productIdsOfThisImport(): Query = MedicinalProductTable
        .select(MedicinalProductTable.id)
        .where { MedicinalProductTable.lastSeenImportId eq importId }

    companion object {
        // try -> instantly answer if the lock is obtained (true) or already taken (false).
        // xact -> automatically free the lock once finished
        const val ADVISORY_LOCK = "pg_try_advisory_xact_lock"

        // Key of the PostgreSQL advisory lock shared by every catalog import: "MICI" in ASCII
        const val IMPORT_LOCK_KEY = 0x4D494349L
    }
}

private const val MAX_LOGGED_CODES = 10
private const val CONDITIONS_WITHOUT_EFFECT_FILE = "/catalog/dispensing-conditions-without-effect.txt"
private val logger = LoggerFactory.getLogger(CatalogWriter::class.java)

// The conditions known to keep the product neither for the hospital nor on prescription, one per line
private val conditionsWithoutEffect: Set<String> by lazy {
    val file = checkNotNull(CatalogWriter::class.java.getResourceAsStream(CONDITIONS_WITHOUT_EFFECT_FILE)) {
        "$CONDITIONS_WITHOUT_EFFECT_FILE is missing"
    }
    file.bufferedReader().useLines { lines -> lines.filter(String::isNotBlank).toSet() }
}

private fun warnSkipped(importId: Long, what: String, cisCodes: List<String>) {
    if (cisCodes.isEmpty()) return
    val examples = cisCodes.distinct().take(MAX_LOGGED_CODES).joinToString()
    logger.warn(
        "Import {}: {} {} skipped, their CIS code is not among the products of the source (e.g. {})",
        importId,
        cisCodes.size,
        what,
        examples,
    )
}

// A condition the rule does not know may be a known one the source rewrote: the medication sheet would lose it silently
private fun warnUnknownConditions(importId: Long, conditions: List<SourceDispensingCondition>) {
    val labels = conditions.mapTo(LinkedHashSet()) { it.label }
    val unknown = labels.filterNot { Dispensing.hasEffect(it) || it in conditionsWithoutEffect }
    if (unknown.isEmpty()) return
    logger.warn(
        "Import {}: dispensing conditions unknown to the medication sheet, to add to Dispensing or to {}: {}",
        importId,
        CONDITIONS_WITHOUT_EFFECT_FILE,
        unknown.joinToString(separator = " | "),
    )
}
