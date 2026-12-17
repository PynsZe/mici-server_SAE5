package fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm

import fr.univnantes.iut.info.mici.server.catalog.domain.AuthorizationStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.PresentationMarketingStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.ProductMarketingStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.SubstanceNature
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BdpmLabelsTest {

    @Test
    fun `translates every authorization label of the BDPM`() {
        val labels = mapOf(
            "Autorisation active" to AuthorizationStatus.ACTIVE,
            "Autorisation abrogée" to AuthorizationStatus.ABROGATED,
            "Autorisation suspendue" to AuthorizationStatus.SUSPENDED,
            "Autorisation retirée" to AuthorizationStatus.WITHDRAWN,
            "Autorisation archivée" to AuthorizationStatus.ARCHIVED,
        )
        assertEquals(expected = labels, actual = labels.mapValues { (label) -> BdpmLabels.authorizationStatus(label) })
    }

    @Test
    fun `translates every product marketing label of the BDPM`() {
        assertEquals(
            expected = listOf(ProductMarketingStatus.MARKETED, ProductMarketingStatus.NOT_MARKETED),
            actual = listOf("Commercialisée", "Non commercialisée").map(BdpmLabels::productMarketingStatus),
        )
    }

    @Test
    fun `translates every presentation marketing label of the BDPM`() {
        val labels = mapOf(
            "Déclaration de commercialisation" to PresentationMarketingStatus.DECLARED,
            "Déclaration d'arrêt de commercialisation" to PresentationMarketingStatus.DISCONTINUED,
            "Déclaration de suspension de commercialisation" to PresentationMarketingStatus.SUSPENDED,
            "Reprise de commercialisation" to PresentationMarketingStatus.RESUMED,
        )
        assertEquals(
            expected = labels,
            actual = labels.mapValues { (label) -> BdpmLabels.presentationMarketingStatus(label) },
        )
    }

    @Test
    fun `translates the end of marketing for lack of authorization as discontinued`() {
        assertEquals(
            expected = PresentationMarketingStatus.DISCONTINUED,
            actual = BdpmLabels.presentationMarketingStatus(
                "Arrêt de commercialisation (le médicament n'a plus d'autorisation)",
            ),
        )
    }

    @Test
    fun `translates the substance natures`() {
        assertEquals(
            expected = listOf(SubstanceNature.ACTIVE_SUBSTANCE, SubstanceNature.THERAPEUTIC_FRACTION),
            actual = listOf("SA", "FT").map(BdpmLabels::substanceNature),
        )
    }

    @Test
    fun `refuses an unknown label and names it, so that it can be added`() {
        val error =
            assertFailsWith<IllegalArgumentException> { BdpmLabels.authorizationStatus("Autorisation inconnue") }
        assertContains(charSequence = error.message.orEmpty(), other = "Autorisation inconnue")
        assertFailsWith<IllegalArgumentException> { BdpmLabels.productMarketingStatus("commercialisée") }
        assertFailsWith<IllegalArgumentException> { BdpmLabels.presentationMarketingStatus("") }
        assertFailsWith<IllegalArgumentException> { BdpmLabels.substanceNature("XX") }
    }
}
