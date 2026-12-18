package fr.univnantes.iut.info.mici.server.catalog.infrastructure

import fr.univnantes.iut.info.mici.server.catalog.application.ImportCatalog
import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSource
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm.BdpmCatalogueSource
import fr.univnantes.iut.info.mici.server.testing.IntegrationDatabase
import fr.univnantes.iut.info.mici.server.testing.IntegrationDatabase.transaction
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.BeforeEach
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

// The class shown by the phone: the row of atc_class whose prefix is the longest start of the ATC code (api-catalog.md)
class TherapeuticClassIntegrationTest {

    private val importCatalog = ImportCatalog(ExposedCatalogImportRepository(IntegrationDatabase.database))

    @BeforeEach
    fun emptyCatalog() {
        IntegrationDatabase.truncateTables()
    }

    @Test
    fun `the sample import gives adalimumab its ATC code, its class and the Biothérapie label`() {
        import(BdpmCatalogueSource(directory = SAMPLE_FILES, updatedOn = null))

        assertEquals(
            expected = ShownClass(atcCode = "L04AB04", label = "Anti-TNF alpha", isBiotherapy = true),
            actual = shownClass(cisCode = HUMIRA),
        )
        assertEquals(
            expected = ShownClass(atcCode = "A07EC02", label = "Aminosalicylé", isBiotherapy = false),
            actual = shownClass(cisCode = PENTASA),
        )
    }

    @Test
    fun `a product without ATC code has neither class nor label`() {
        import(BdpmCatalogueSource(directory = SAMPLE_FILES, updatedOn = null))

        assertEquals(
            expected = ShownClass(atcCode = null, label = null, isBiotherapy = null),
            actual = shownClass(cisCode = SAMPLE_WITHOUT_ATC),
        )
    }

    @Test
    fun `the longest prefix gives the class`() {
        import(sourceWithCodes(mapOf(ENTYVIO to "L04AG05", OCREVUS to "L04AG08")))

        assertEquals(
            expected = ShownClass(atcCode = "L04AG05", label = "Anti-intégrine", isBiotherapy = true),
            actual = shownClass(cisCode = ENTYVIO),
        )
        assertEquals(
            expected = ShownClass(atcCode = "L04AG08", label = "Anticorps monoclonal", isBiotherapy = true),
            actual = shownClass(cisCode = OCREVUS),
        )
    }

    @Test
    fun `butylscopolamine is an antispasmodic, atropine has no class`() {
        import(sourceWithCodes(mapOf(SCOBUREN to "A03BB01", ATROPINE to "A03BA01")))

        assertEquals(
            expected = ShownClass(atcCode = "A03BB01", label = "Antispasmodique", isBiotherapy = false),
            actual = shownClass(cisCode = SCOBUREN),
        )
        assertEquals(
            expected = ShownClass(atcCode = "A03BA01", label = null, isBiotherapy = null),
            actual = shownClass(cisCode = ATROPINE),
        )
    }

    @Test
    fun `an ATC code outside the classes of the team gives no class`() {
        val codes = mapOf(SIMVASTATIN to "C10AA01", SUMATRIPTAN to "N02CC01", METOCLOPRAMIDE to "A03FA01")
        import(sourceWithCodes(codes))

        codes.forEach { (cisCode, atcCode) ->
            assertEquals(
                expected = ShownClass(atcCode = atcCode, label = null, isBiotherapy = null),
                actual = shownClass(cisCode = cisCode),
            )
        }
    }

    private data class ShownClass(val atcCode: String?, val label: String?, val isBiotherapy: Boolean?)

    private fun import(source: CatalogueSource) {
        runBlocking { importCatalog(source) }
    }

    private fun sourceWithCodes(codes: Map<String, String>) = InMemoryCatalogueSource(
        products = codes.keys.map { cisCode -> product(cisCode = cisCode) },
        productAtcCodes = codes.map { (cisCode, atcCode) -> productAtc(cisCode = cisCode, atcCode = atcCode) },
    )

    // The CIS codes are constants of this test: nothing typed by a user reaches the SQL
    private fun shownClass(cisCode: String): ShownClass = transaction {
        rows(
            "SELECT a.atc_code, c.label, c.is_biotherapy FROM medicinal_product p " +
                "LEFT JOIN product_atc a ON a.product_id = p.id " +
                "LEFT JOIN atc_class c ON starts_with(a.atc_code, c.atc_prefix) " +
                "WHERE p.cis_code = '$cisCode' ORDER BY length(c.atc_prefix) DESC LIMIT 1",
        ) { row ->
            ShownClass(
                atcCode = row.getString("atc_code"),
                label = row.getString("label"),
                isBiotherapy = row.getBoolean("is_biotherapy").takeUnless { row.wasNull() },
            )
        }.single()
    }

    private companion object {
        // Gradle runs the tests from the folder of the project
        val SAMPLE_FILES: Path = Path.of("src/test/resources/bdpm")
        const val HUMIRA = "60234100"
        const val PENTASA = "61000001"
        const val SAMPLE_WITHOUT_ATC = "62000002"
        const val ENTYVIO = "60000001"
        const val OCREVUS = "60000002"
        const val SIMVASTATIN = "60000003"
        const val SUMATRIPTAN = "60000004"
        const val METOCLOPRAMIDE = "60000005"
        const val SCOBUREN = "60000006"
        const val ATROPINE = "60000007"
    }
}
