package fr.univnantes.iut.info.mici.server.catalog.infrastructure

import fr.univnantes.iut.info.mici.server.testing.IntegrationDatabase
import fr.univnantes.iut.info.mici.server.testing.IntegrationDatabase.transaction
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update
import org.junit.jupiter.api.BeforeEach
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CatalogTablesIntegrationTest {

    @BeforeEach
    fun emptyCatalog() {
        IntegrationDatabase.truncateTables()
    }

    @Test
    fun `the migration creates every table of the catalog`() {
        val tables = transaction {
            rows(
                "SELECT table_name FROM information_schema.tables " +
                    "WHERE table_schema = current_schema() AND table_name <> 'flyway_schema_history'",
            ) { it.getString("table_name") }
        }
        assertEquals(expected = CATALOG_TABLES, actual = tables.toSet())
    }

    @Test
    fun `an import keeps its source fingerprint`() {
        val fingerprint = "0123456789abcdef".repeat(4)
        transaction { insertImport(sourceFingerprint = fingerprint) }

        transaction {
            assertEquals(
                expected = fingerprint,
                actual = CatalogImportTable.selectAll().single()[CatalogImportTable.sourceFingerprint],
            )
        }
    }

    @Test
    fun `the Exposed tables write and read a complete catalog`() {
        val productId = transaction {
            val importId = insertImport()
            val productId = insertProduct(importId = importId)
            val substances = insertSubstance(code = "1") to insertSubstance(code = "2", name = "CODÉINE")
            insertPresentation(productId = productId, importId = importId)
            insertProductSubstance(productId = productId, substanceId = substances.first)
            insertProductExcipient(productId = productId, excipientId = insertExcipient())
            insertGenericGroupMember(groupId = insertGenericGroup(), productId = productId)
            insertProductAtc(productId = productId)
            insertDispensingCondition(productId = productId)
            insertProductDispensing(productId = productId)
            insertInteraction(substances)
            productId
        }

        transaction {
            val product = MedicinalProductTable.selectAll().where { MedicinalProductTable.id eq productId }.single()
            assertEquals(expected = "60000001", actual = product[MedicinalProductTable.cisCode])
            assertEquals(expected = emptyList(), actual = product[MedicinalProductTable.administrationRoutes])
            val presentation = ProductPresentationTable.selectAll().single()
            assertEquals(expected = "1.16".toBigDecimal(), actual = presentation[ProductPresentationTable.priceEur])
            assertEquals(
                expected = 65,
                actual = presentation[ProductPresentationTable.reimbursementRatePercent]?.toInt(),
            )
            assertEquals(
                expected = "running",
                actual = CatalogImportTable.selectAll().single()[CatalogImportTable.status],
            )
            listOf(
                ProductSubstanceTable,
                ExcipientTable,
                ProductExcipientTable,
                GenericGroupTable,
                GenericGroupMemberTable,
                ProductAtcTable,
                DispensingConditionTable,
                ProductDispensingTable,
                InteractionTable,
            ).forEach { table ->
                assertEquals(
                    expected = 1,
                    actual = table.selectAll().count(),
                    message = table.tableName,
                )
            }
        }
    }

    @Test
    fun `the migration writes the therapeutic classes kept by the team`() {
        val classes = transaction { AtcClassTable.selectAll().toList() }

        assertEquals(expected = 16, actual = classes.map { it[AtcClassTable.label] }.toSet().size)
        assertEquals(
            expected = setOf("L04AB", "L04AC", "L04AG", "L04AG03", "L04AG05"),
            actual = classes.filter { it[AtcClassTable.biotherapy] }.map { it[AtcClassTable.atcPrefix] }.toSet(),
        )
    }

    @Test
    fun `every table with an updated_at column has the set_updated_at trigger`() {
        val (withColumn, withTrigger) = transaction {
            rows(
                "SELECT table_name FROM information_schema.columns " +
                    "WHERE table_schema = current_schema() AND column_name = 'updated_at'",
            ) { it.getString("table_name") }.toSet() to
                rows(
                    "SELECT event_object_table FROM information_schema.triggers " +
                        "WHERE trigger_schema = current_schema() AND event_manipulation = 'UPDATE' " +
                        "AND action_statement = 'EXECUTE FUNCTION set_updated_at()'",
                ) { it.getString("event_object_table") }.toSet()
        }
        assertEquals(expected = TABLES_WITH_UPDATED_AT, actual = withColumn)
        assertEquals(expected = withColumn, actual = withTrigger)
    }

    @Test
    fun `an update refreshes updated_at`() {
        val substanceId = transaction { insertSubstance() }
        // now() is the start time of the transaction: the update must run in another one
        transaction { SubstanceTable.update({ SubstanceTable.id eq substanceId }) { it[name] = "PARACETAMOL" } }

        val (createdAt, updatedAt) = transaction {
            rows("SELECT created_at, updated_at FROM substance") {
                it.getTimestamp("created_at").toInstant() to it.getTimestamp("updated_at").toInstant()
            }.single()
        }
        assertTrue(updatedAt > createdAt, "updated_at $updatedAt is not after created_at $createdAt")
    }

    @Test
    fun `the names of substances and products have a trigram index`() {
        val trigramIndexes = transaction {
            rows(
                "SELECT tablename FROM pg_indexes " +
                    "WHERE schemaname = current_schema() AND indexdef LIKE '%gin_trgm_ops%'",
            ) { it.getString("tablename") }
        }
        assertEquals(expected = listOf("medicinal_product", "substance"), actual = trigramIndexes.sorted())
    }

    @Test
    fun `the indexed name expression ignores case and accents`() {
        transaction { insertSubstance(name = "PARACÉTAMOL") }
        val found = transaction {
            rows("SELECT name FROM substance WHERE immutable_unaccent(lower(name)) LIKE '%paracetamol%'") {
                it.getString("name")
            }
        }
        assertEquals(expected = listOf("PARACÉTAMOL"), actual = found)
    }

    private companion object {
        val TABLES_WITH_UPDATED_AT = setOf(
            "catalog_import",
            "substance",
            "medicinal_product",
            "product_presentation",
            "excipient",
            "generic_group",
            "interaction",
        )
        val CATALOG_TABLES = TABLES_WITH_UPDATED_AT +
            setOf(
                "product_substance",
                "product_excipient",
                "generic_group_member",
                "product_atc",
                "atc_class",
                "dispensing_condition",
                "product_dispensing",
                "catalog_file",
            )
    }
}
