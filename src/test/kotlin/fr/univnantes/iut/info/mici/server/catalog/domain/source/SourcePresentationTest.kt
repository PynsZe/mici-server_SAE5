package fr.univnantes.iut.info.mici.server.catalog.domain.source

import fr.univnantes.iut.info.mici.server.catalog.domain.Cip13
import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode
import fr.univnantes.iut.info.mici.server.catalog.domain.PresentationMarketingStatus
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class SourcePresentationTest {

    private fun presentation(
        label: String = "2 seringues préremplies",
        rate: Int? = 65,
        price: BigDecimal? = "1466.29".toBigDecimal(),
    ) = SourcePresentation(
        cisCode = CisCode("60234100"),
        cip13 = Cip13("3400936403114"),
        cip7 = "3640311",
        label = label,
        marketingStatus = PresentationMarketingStatus.DECLARED,
        reimbursementRatePercent = rate,
        priceEur = price,
        priceWithFeesEur = price,
        dispensingFeeEur = null,
    )

    @Test
    fun `keeps its price`() {
        assertEquals(expected = "1466.29".toBigDecimal(), actual = presentation().priceEur)
    }

    @Test
    fun `accepts no price and no rate, as for a hospital medicine`() {
        assertNull(presentation(rate = null, price = null).priceEur)
    }

    @Test
    fun `accepts the rates 0 and 100`() {
        val rates = listOf(0, 100)
        assertEquals(expected = rates, actual = rates.map { presentation(rate = it).reimbursementRatePercent })
    }

    @Test
    fun `refuses a blank label`() {
        assertFailsWith<IllegalArgumentException> { presentation(label = "") }
    }

    @Test
    fun `refuses a rate outside 0 to 100`() {
        listOf(-1, 101).forEach { rate ->
            assertFailsWith<IllegalArgumentException>(message = "$rate") { presentation(rate = rate) }
        }
    }

    @Test
    fun `refuses a negative price`() {
        assertFailsWith<IllegalArgumentException> { presentation(price = "-0.01".toBigDecimal()) }
    }
}
