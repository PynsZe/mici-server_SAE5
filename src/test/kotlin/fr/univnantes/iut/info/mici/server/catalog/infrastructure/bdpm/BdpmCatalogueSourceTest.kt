package fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm

import fr.univnantes.iut.info.mici.server.catalog.domain.AtcCode
import fr.univnantes.iut.info.mici.server.catalog.domain.AuthorizationStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.Cip13
import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode
import fr.univnantes.iut.info.mici.server.catalog.domain.PresentationMarketingStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.ProductMarketingStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.SubstanceNature
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceComposition
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceDispensingCondition
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceGenericGroupMember
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourcePresentation
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceProduct
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceProductAtc
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

/** Reads the samples of src/test/resources/bdpm, which keep the encodings and line endings of the real files. */
class BdpmCatalogueSourceTest {

    private val samples = Path.of(requireNotNull(javaClass.getResource("/bdpm")).toURI())
    private val source = BdpmCatalogueSource(directory = samples, updatedOn = LocalDate.of(2026, 12, 10))

    @Test
    fun `is named bdpm and gives the date it was created with`() {
        assertEquals(expected = "bdpm" to LocalDate.of(2026, 12, 10), actual = source.name to source.updatedOn())
    }

    @Test
    fun `reads the products, from a file in Windows-1252`() {
        val products = source.products().toList()

        assertEquals(expected = 3, actual = products.size)
        assertEquals(
            expected = SourceProduct(
                cisCode = CisCode("60234100"),
                name = "HUMIRA 40 mg, solution injectable en seringue préremplie",
                pharmaceuticalForm = "solution injectable",
                administrationRoutes = listOf("sous-cutanée"),
                authorizationStatus = AuthorizationStatus.ACTIVE,
                marketingStatus = ProductMarketingStatus.MARKETED,
                authorizationDate = LocalDate.of(2003, 9, 8),
            ),
            actual = products.first(),
        )
        assertEquals(expected = "comprimé", actual = products[1].pharmaceuticalForm)
        assertEquals(expected = "MÉDICAMENT D’EXEMPLE, pommade", actual = products[2].name)
        assertEquals(expected = listOf("cutanée", "orale"), actual = products[2].administrationRoutes)
    }

    @Test
    fun `reads the presentations, from a file in UTF-8, with their prices and rates`() {
        val presentations = source.presentations().toList()

        assertEquals(
            expected = SourcePresentation(
                cisCode = CisCode("60234100"),
                cip13 = Cip13("3400936403114"),
                cip7 = "3640311",
                label = "2 seringues préremplies",
                marketingStatus = PresentationMarketingStatus.DECLARED,
                reimbursementRatePercent = 65,
                priceEur = "1466.29".toBigDecimal(),
                priceWithFeesEur = "1467.31".toBigDecimal(),
                dispensingFeeEur = "1.02".toBigDecimal(),
            ),
            actual = presentations.first(),
        )
        assertEquals(expected = 100, actual = presentations[1].reimbursementRatePercent)
    }

    @Test
    fun `reads a presentation without price nor rate, whose product lost its authorization`() {
        val presentation = source.presentations().last()

        assertEquals(
            expected = listOf(PresentationMarketingStatus.DISCONTINUED, null, null, null, null),
            actual = with(presentation) {
                listOf(marketingStatus, reimbursementRatePercent, priceEur, priceWithFeesEur, dispensingFeeEur)
            },
        )
    }

    @Test
    fun `reads the compositions, with or without a dosage`() {
        val compositions = source.compositions().toList()

        assertEquals(
            expected = SourceComposition(
                cisCode = CisCode("60234100"),
                pharmaceuticalElement = "solution",
                substanceCode = "42355",
                substanceName = "ADALIMUMAB",
                dosage = "40 mg",
                dosageReference = "0,4 ml",
                nature = SubstanceNature.ACTIVE_SUBSTANCE,
                linkNumber = 1,
            ),
            actual = compositions.first(),
        )
        assertEquals(
            expected = listOf("05319", "SUBSTANCE D’EXEMPLE", null, null),
            actual = with(compositions.last()) { listOf(substanceCode, substanceName, dosage, dosageReference) },
        )
    }

    @Test
    fun `reads the generic groups, skipping blank lines`() {
        assertEquals(
            expected = listOf(
                SourceGenericGroupMember(
                    groupCode = "12",
                    groupLabel = "MÉSALAZINE 500 mg - PENTASA 500 mg, comprimé",
                    cisCode = CisCode("61000001"),
                    genericType = 0,
                    sortOrder = 1,
                ),
                SourceGenericGroupMember(
                    groupCode = "12",
                    groupLabel = "MÉSALAZINE 500 mg - PENTASA 500 mg, comprimé",
                    cisCode = CisCode("62000002"),
                    genericType = 1,
                    sortOrder = null,
                ),
            ),
            actual = source.genericGroupMembers().toList(),
        )
    }

    @Test
    fun `reads the ATC codes, only for the products that have one`() {
        assertEquals(
            expected = listOf(
                SourceProductAtc(cisCode = CisCode("60234100"), atcCode = AtcCode("L04AB04")),
                SourceProductAtc(cisCode = CisCode("61000001"), atcCode = AtcCode("A07EC02")),
            ),
            actual = source.productAtcCodes().toList(),
        )
    }

    @Test
    fun `reads every dispensing condition as the file writes it, duplicate included`() {
        assertEquals(
            expected = listOf(
                SourceDispensingCondition(cisCode = CisCode("60234100"), label = "liste I"),
                SourceDispensingCondition(
                    cisCode = CisCode("60234100"),
                    label = "prescription réservée aux spécialistes et services HEPATO/GASTRO-ENTEROLOGIE",
                ),
                SourceDispensingCondition(cisCode = CisCode("61000001"), label = "liste II"),
                SourceDispensingCondition(cisCode = CisCode("61000001"), label = "liste II"),
                SourceDispensingCondition(cisCode = CisCode("62000002"), label = "réservé à l'usage HOSPITALIER"),
            ),
            actual = source.dispensingConditions().toList(),
        )
    }

    @Test
    fun `fails when a file is missing`(@TempDir empty: Path) {
        val emptySource = BdpmCatalogueSource(directory = empty, updatedOn = null)
        assertFailsWith<NoSuchFileException> { emptySource.products().toList() }
    }

    @Test
    fun `gives the same fingerprint for the same files, whatever their folder and date`(@TempDir copy: Path) {
        copySamples(to = copy)

        assertEquals(
            expected = source.fingerprint(),
            actual = BdpmCatalogueSource(directory = copy, updatedOn = null).fingerprint(),
        )
    }

    @Test
    fun `gives another fingerprint when one file changes`(@TempDir copy: Path) {
        copySamples(to = copy)
        Files.writeString(copy.resolve(PRESENTATIONS_FILE), "\n", StandardOpenOption.APPEND)

        assertNotEquals(
            illegal = source.fingerprint(),
            actual = BdpmCatalogueSource(directory = copy, updatedOn = null).fingerprint(),
        )
    }

    @Test
    fun `gives another fingerprint when the dispensing conditions change`(@TempDir copy: Path) {
        copySamples(to = copy)
        Files.writeString(copy.resolve(DISPENSING_CONDITIONS_FILE), "\n", StandardOpenOption.APPEND)

        assertNotEquals(
            illegal = source.fingerprint(),
            actual = BdpmCatalogueSource(directory = copy, updatedOn = null).fingerprint(),
        )
    }

    @Test
    fun `gives another fingerprint when a line moves from one file to the next`(
        @TempDir before: Path,
        @TempDir after: Path,
    ) {
        copySamples(to = before)
        copySamples(to = after)
        Files.writeString(before.resolve(PRODUCTS_FILE), MOVED_LINE, StandardOpenOption.APPEND)
        Files.writeString(
            after.resolve(PRESENTATIONS_FILE),
            MOVED_LINE + Files.readString(after.resolve(PRESENTATIONS_FILE)),
        )

        assertNotEquals(
            illegal = BdpmCatalogueSource(directory = before, updatedOn = null).fingerprint(),
            actual = BdpmCatalogueSource(directory = after, updatedOn = null).fingerprint(),
        )
    }

    @Test
    fun `cannot give a fingerprint when a file is missing`(@TempDir empty: Path) {
        assertFailsWith<NoSuchFileException> { BdpmCatalogueSource(directory = empty, updatedOn = null).fingerprint() }
    }

    private fun copySamples(to: Path) {
        Files.list(samples).use { files -> files.forEach { file -> Files.copy(file, to.resolve(file.fileName)) } }
    }

    private companion object {
        const val PRODUCTS_FILE = "CIS_bdpm.txt"
        const val PRESENTATIONS_FILE = "CIS_CIP_bdpm.txt"
        const val DISPENSING_CONDITIONS_FILE = "CIS_CPD_bdpm.txt"
        const val MOVED_LINE = "moved line\n"
    }
}
