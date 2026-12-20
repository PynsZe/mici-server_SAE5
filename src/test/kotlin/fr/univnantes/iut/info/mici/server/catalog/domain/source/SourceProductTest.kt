package fr.univnantes.iut.info.mici.server.catalog.domain.source

import fr.univnantes.iut.info.mici.server.catalog.domain.AuthorizationStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode
import fr.univnantes.iut.info.mici.server.catalog.domain.ProductMarketingStatus
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SourceProductTest {

    private fun product(name: String = "HUMIRA 40 mg, solution injectable") = SourceProduct(
        cisCode = CisCode("60234100"),
        name = name,
        pharmaceuticalForm = "solution injectable",
        administrationRoutes = listOf("sous-cutanée"),
        authorizationStatus = AuthorizationStatus.ACTIVE,
        marketingStatus = ProductMarketingStatus.MARKETED,
        authorizationDate = LocalDate.of(2003, 9, 8),
    )

    @Test
    fun `keeps its name`() {
        assertEquals(expected = "HUMIRA 40 mg, solution injectable", actual = product().name)
    }

    @Test
    fun `refuses a blank name`() {
        assertFailsWith<IllegalArgumentException> { product(name = " ") }
    }
}
