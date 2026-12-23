package fr.univnantes.iut.info.mici.server.catalog.infrastructure

import fr.univnantes.iut.info.mici.server.testing.IntegrationDatabase
import fr.univnantes.iut.info.mici.server.testing.IntegrationDatabase.transaction
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.exceptions.ExposedSQLException
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.junit.jupiter.api.BeforeEach
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

// Each test breaks one rule of the migrations on an otherwise valid row, and expects PostgreSQL to refuse it
class CatalogConstraintsIntegrationTest {

    // Each test starts on an empty catalog with these rows
    private var seeded: Seed? = null
    private val seed get() = checkNotNull(seeded) { "seedCatalog() runs before each test" }

    @BeforeEach
    fun seedCatalog() {
        IntegrationDatabase.truncateTables()
        seeded = transaction {
            val importId = insertImport()
            Seed(
                importId = importId,
                productId = insertProduct(importId = importId),
                substanceIds = insertSubstance(code = "1") to insertSubstance(code = "2", name = "CODÉINE"),
                excipientId = insertExcipient(),
                groupId = insertGenericGroup(),
            )
        }
    }

    private data class Seed(
        val importId: Long,
        val productId: Long,
        val substanceIds: Pair<Long, Long>,
        val excipientId: Long,
        val groupId: Long,
    )

    // SQLSTATE codes of PostgreSQL (https://www.postgresql.org/docs/current/errcodes-appendix.html)
    private enum class Violation(val sqlState: String) {
        FOREIGN_KEY("23503"),
        UNIQUE("23505"),
        CHECK("23514"),
    }

    // catalog_import

    @Test
    fun `an import needs a source`() = assertRejected(Violation.CHECK) { insertImport(source = "") }

    @Test
    fun `an import status is running, succeeded or failed`() =
        assertRejected(Violation.CHECK) { insertImport(status = "done") }

    @Test
    fun `an import cannot finish before it starts`() =
        assertRejected(Violation.CHECK) { insertImport(finishedAt = OffsetDateTime.now().minusDays(1)) }

    @Test
    fun `a fingerprint shorter than 64 characters is rejected`() =
        assertRejected(Violation.CHECK) { insertImport(sourceFingerprint = "0".repeat(63)) }

    @Test
    fun `a fingerprint with a non-hexadecimal character is rejected`() =
        assertRejected(Violation.CHECK) { insertImport(sourceFingerprint = "0".repeat(63) + "g") }

    // substance

    @Test
    fun `a substance needs a code`() = assertRejected(Violation.CHECK) { insertSubstance(code = "") }

    @Test
    fun `a substance needs a name`() = assertRejected(Violation.CHECK) { insertSubstance(code = "3", name = "") }

    @Test
    fun `two substances cannot share a code`() = assertRejected(Violation.UNIQUE) { insertSubstance(code = "1") }

    // medicinal_product

    @Test
    fun `a CIS code with 7 digits is refused`() = assertRejected(Violation.CHECK) { product(cisCode = "6000000") }

    @Test
    fun `a CIS code with 9 digits is refused`() = assertRejected(Violation.CHECK) { product(cisCode = "600000001") }

    @Test
    fun `a CIS code with a letter is refused`() = assertRejected(Violation.CHECK) { product(cisCode = "6000000A") }

    @Test
    fun `two products cannot share a CIS code`() = assertRejected(Violation.UNIQUE) { product(cisCode = "60000001") }

    @Test
    fun `a product needs a name`() = assertRejected(Violation.CHECK) { product(name = "") }

    @Test
    fun `an unknown authorization status is refused`() =
        assertRejected(Violation.CHECK) { product(authorizationStatus = "Autorisation active") }

    @Test
    fun `an unknown product marketing status is refused`() =
        assertRejected(Violation.CHECK) { product(marketingStatus = "declared") }

    @Test
    fun `a product refers to an existing import`() = assertRejected(Violation.FOREIGN_KEY) {
        insertProduct(importId = MISSING_ID, cisCode = OTHER_CIS)
    }

    // product_presentation

    @Test
    fun `a CIP13 code with 12 digits is refused`() =
        assertRejected(Violation.CHECK) { presentation(Presentation(cip13 = "340093000000")) }

    @Test
    fun `a CIP13 code with a letter is refused`() =
        assertRejected(Violation.CHECK) { presentation(Presentation(cip13 = "340093000000X")) }

    @Test
    fun `two presentations cannot share a CIP13 code`() = assertRejected(Violation.UNIQUE) {
        presentation(Presentation(cip7 = "3000001"))
        presentation(Presentation(cip7 = "3000002"))
    }

    @Test
    fun `a CIP7 code with 8 digits is refused`() =
        assertRejected(Violation.CHECK) { presentation(Presentation(cip7 = "30000001")) }

    @Test
    fun `a presentation needs a label`() = assertRejected(Violation.CHECK) { presentation(Presentation(label = "")) }

    @Test
    fun `an unknown presentation marketing status is refused`() =
        assertRejected(Violation.CHECK) { presentation(Presentation(marketingStatus = "marketed")) }

    @Test
    fun `a reimbursement rate above 100 percent is refused`() =
        assertRejected(Violation.CHECK) { presentation(Presentation(reimbursementRatePercent = 101)) }

    @Test
    fun `a negative reimbursement rate is refused`() =
        assertRejected(Violation.CHECK) { presentation(Presentation(reimbursementRatePercent = -1)) }

    @Test
    fun `a negative price is refused`() =
        assertRejected(Violation.CHECK) { presentation(Presentation(price = NEGATIVE_PRICE)) }

    @Test
    fun `a negative price with fees is refused`() =
        assertRejected(Violation.CHECK) { presentation(Presentation(priceWithFees = NEGATIVE_PRICE)) }

    @Test
    fun `a negative dispensing fee is refused`() =
        assertRejected(Violation.CHECK) { presentation(Presentation(dispensingFee = NEGATIVE_PRICE)) }

    @Test
    fun `a presentation refers to an existing product`() = assertRejected(Violation.FOREIGN_KEY) {
        insertPresentation(productId = MISSING_ID, importId = seed.importId)
    }

    @Test
    fun `a presentation refers to an existing import`() = assertRejected(Violation.FOREIGN_KEY) {
        insertPresentation(productId = seed.productId, importId = MISSING_ID)
    }

    // product_substance

    @Test
    fun `a substance nature is SA or FT`() = assertRejected(Violation.CHECK) { composition(nature = "XX") }

    @Test
    fun `the same substance is listed once per element and link number of a product`() =
        assertRejected(Violation.UNIQUE) {
            composition()
            composition()
        }

    @Test
    fun `the same substance can have two dosages in one element with distinct link numbers`() {
        transaction {
            composition(linkNumber = 1)
            composition(linkNumber = 2)
        }
    }

    @Test
    fun `a composition refers to an existing substance`() = assertRejected(Violation.FOREIGN_KEY) {
        insertProductSubstance(productId = seed.productId, substanceId = MISSING_ID)
    }

    @Test
    fun `a composition refers to an existing product`() = assertRejected(Violation.FOREIGN_KEY) {
        insertProductSubstance(productId = MISSING_ID, substanceId = seed.substanceIds.first)
    }

    // excipient, product_excipient

    @Test
    fun `an excipient needs a name`() = assertRejected(Violation.CHECK) { insertExcipient(name = "") }

    @Test
    fun `two excipients cannot share a name`() = assertRejected(Violation.UNIQUE) { insertExcipient() }

    @Test
    fun `an excipient is linked once to a product`() = assertRejected(Violation.UNIQUE) {
        insertProductExcipient(productId = seed.productId, excipientId = seed.excipientId)
        insertProductExcipient(productId = seed.productId, excipientId = seed.excipientId)
    }

    @Test
    fun `a product excipient refers to an existing excipient`() = assertRejected(Violation.FOREIGN_KEY) {
        insertProductExcipient(productId = seed.productId, excipientId = MISSING_ID)
    }

    // generic_group, generic_group_member

    @Test
    fun `a generic group needs a code`() = assertRejected(Violation.CHECK) { insertGenericGroup(code = "") }

    @Test
    fun `a generic group needs a label`() =
        assertRejected(Violation.CHECK) { insertGenericGroup(code = "2", label = "") }

    @Test
    fun `two generic groups cannot share a code`() = assertRejected(Violation.UNIQUE) { insertGenericGroup() }

    @Test
    fun `a generic type above 4 is refused`() = assertRejected(Violation.CHECK) { groupMember(genericType = 5) }

    @Test
    fun `a negative generic type is refused`() = assertRejected(Violation.CHECK) { groupMember(genericType = -1) }

    @Test
    fun `a product is a member of a generic group once`() = assertRejected(Violation.UNIQUE) {
        groupMember(genericType = 0)
        groupMember(genericType = 1)
    }

    @Test
    fun `a generic group member refers to an existing group`() = assertRejected(Violation.FOREIGN_KEY) {
        insertGenericGroupMember(groupId = MISSING_ID, productId = seed.productId)
    }

    // product_atc

    @Test
    fun `an ATC code shorter than a level 4 code is refused`() =
        assertRejected(Violation.CHECK) { insertProductAtc(productId = seed.productId, atcCode = "N02B") }

    @Test
    fun `an ATC code in lower case is refused`() =
        assertRejected(Violation.CHECK) { insertProductAtc(productId = seed.productId, atcCode = "n02be01") }

    @Test
    fun `a product has one ATC code`() = assertRejected(Violation.UNIQUE) {
        insertProductAtc(productId = seed.productId)
        insertProductAtc(productId = seed.productId, atcCode = "N02BE")
    }

    @Test
    fun `an ATC code refers to an existing product`() =
        assertRejected(Violation.FOREIGN_KEY) { insertProductAtc(productId = MISSING_ID) }

    // dispensing_condition

    @Test
    fun `a dispensing condition needs a label`() =
        assertRejected(Violation.CHECK) { insertDispensingCondition(productId = seed.productId, label = "") }

    @Test
    fun `a product has each dispensing condition once`() = assertRejected(Violation.UNIQUE) {
        insertDispensingCondition(productId = seed.productId)
        insertDispensingCondition(productId = seed.productId)
    }

    @Test
    fun `a dispensing condition refers to an existing product`() =
        assertRejected(Violation.FOREIGN_KEY) { insertDispensingCondition(productId = MISSING_ID) }

    // product_dispensing

    @Test
    fun `a product has one dispensing`() = assertRejected(Violation.UNIQUE) {
        insertProductDispensing(productId = seed.productId)
        insertProductDispensing(productId = seed.productId, hospitalOnly = true)
    }

    @Test
    fun `a dispensing refers to an existing product`() =
        assertRejected(Violation.FOREIGN_KEY) { insertProductDispensing(productId = MISSING_ID) }

    // atc_class

    @Test
    fun `an ATC prefix that does not start an ATC code is refused`() =
        assertRejected(Violation.CHECK) { insertAtcClass(prefix = "C10A0") }

    @Test
    fun `a therapeutic class needs a label`() = assertRejected(Violation.CHECK) { insertAtcClass(label = "") }

    @Test
    fun `an ATC prefix has one class`() = assertRejected(Violation.UNIQUE) { insertAtcClass(prefix = "L04AB") }

    // interaction

    @Test
    fun `an interaction stores its pair with the smallest substance id first`() = assertRejected(Violation.CHECK) {
        val (first, second) = seed.substanceIds
        insertInteraction(substances = second to first)
    }

    @Test
    fun `a substance does not interact with itself`() = assertRejected(Violation.CHECK) {
        insertInteraction(substances = seed.substanceIds.first to seed.substanceIds.first)
    }

    @Test
    fun `an unknown severity is refused`() =
        assertRejected(Violation.CHECK) { insertInteraction(seed.substanceIds, severity = "high") }

    @Test
    fun `an interaction needs a description`() =
        assertRejected(Violation.CHECK) { insertInteraction(seed.substanceIds, description = "") }

    @Test
    fun `an interaction needs a source`() =
        assertRejected(Violation.CHECK) { insertInteraction(seed.substanceIds, source = "") }

    @Test
    fun `a source describes a pair once`() = assertRejected(Violation.UNIQUE) {
        insertInteraction(seed.substanceIds)
        insertInteraction(seed.substanceIds, severity = "consider")
    }

    @Test
    fun `an interaction refers to existing substances`() = assertRejected(Violation.FOREIGN_KEY) {
        insertInteraction(substances = seed.substanceIds.first to MISSING_ID)
    }

    @Test
    fun `a catalog file is catalog or availability`() =
        assertRejected(Violation.CHECK) { insertCatalogFile(importId = seed.importId, name = "notice") }

    @Test
    fun `a catalog file is never empty`() =
        assertRejected(Violation.CHECK) { insertCatalogFile(importId = seed.importId, sizeBytes = 0) }

    @Test
    fun `a sha256 is 64 lowercase hexadecimal characters`() =
        assertRejected(Violation.CHECK) { insertCatalogFile(importId = seed.importId, sha256 = "A".repeat(64)) }

    @Test
    fun `a content fingerprint is 64 lowercase hexadecimal characters`() = assertRejected(Violation.CHECK) {
        insertCatalogFile(importId = seed.importId, contentFingerprint = "a".repeat(63))
    }

    @Test
    fun `a version of a file is published once`() = assertRejected(Violation.UNIQUE) {
        insertCatalogFile(importId = seed.importId)
        insertCatalogFile(importId = seed.importId)
    }

    @Test
    fun `a catalog file comes from an existing import`() =
        assertRejected(Violation.FOREIGN_KEY) { insertCatalogFile(importId = MISSING_ID) }

    // No ON DELETE CASCADE: a referenced row is flagged as withdrawn, never deleted with its dependents

    @Test
    fun `a product with presentations cannot be deleted`() = assertRejected(Violation.FOREIGN_KEY) {
        presentation()
        MedicinalProductTable.deleteWhere { id eq seed.productId }
    }

    @Test
    fun `a substance used by a product cannot be deleted`() = assertRejected(Violation.FOREIGN_KEY) {
        composition()
        SubstanceTable.deleteWhere { id eq seed.substanceIds.first }
    }

    @Test
    fun `an import referenced by a product cannot be deleted`() = assertRejected(Violation.FOREIGN_KEY) {
        CatalogImportTable.deleteWhere { id eq seed.importId }
    }

    @Test
    fun `no foreign key of the catalog cascades`() {
        val deleteRules = transaction {
            rows(
                "SELECT constraint_name, delete_rule FROM information_schema.referential_constraints " +
                    "WHERE constraint_schema = current_schema()",
            ) { row -> row.getString("constraint_name") to row.getString("delete_rule") }
        }
        assertEquals(expected = FOREIGN_KEY_COUNT, actual = deleteRules.size, message = "$deleteRules")
        assertEquals(expected = setOf("NO ACTION"), actual = deleteRules.map { it.second }.toSet(), "$deleteRules")
    }

    // A valid row of the seeded catalog, with one value changed by the test

    private fun product(
        cisCode: String = OTHER_CIS,
        name: String = "DOLIPRANE 1000 mg, comprimé",
        authorizationStatus: String = "active",
        marketingStatus: String = "marketed",
    ) = insertProduct(
        importId = seed.importId,
        cisCode = cisCode,
        name = name,
        authorizationStatus = authorizationStatus,
        marketingStatus = marketingStatus,
    )

    private fun presentation(presentation: Presentation = Presentation()) =
        insertPresentation(productId = seed.productId, importId = seed.importId, presentation = presentation)

    private fun composition(nature: String = "SA", linkNumber: Short = 1) = insertProductSubstance(
        productId = seed.productId,
        substanceId = seed.substanceIds.first,
        nature = nature,
        linkNumber = linkNumber,
    )

    private fun groupMember(genericType: Short) =
        insertGenericGroupMember(groupId = seed.groupId, productId = seed.productId, genericType = genericType)

    private fun assertRejected(expected: Violation, statements: () -> Unit) {
        val error = assertFailsWith<ExposedSQLException> { transaction { statements() } }
        assertEquals(expected = expected.sqlState, actual = error.sqlState, message = error.message)
    }

    private companion object {
        const val MISSING_ID = 999_999L
        const val OTHER_CIS = "60000002"
        const val FOREIGN_KEY_COUNT = 15
        val NEGATIVE_PRICE = "-0.01".toBigDecimal()
    }
}
