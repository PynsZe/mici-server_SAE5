package fr.univnantes.iut.info.mici.server.catalog.domain.source

import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode
import fr.univnantes.iut.info.mici.server.catalog.domain.SubstanceNature
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SourceCompositionTest {

    private fun composition(element: String = "solution", code: String = "42355", name: String = "ADALIMUMAB") =
        SourceComposition(
            cisCode = CisCode("60234100"),
            pharmaceuticalElement = element,
            substanceCode = code,
            substanceName = name,
            dosage = "40 mg",
            dosageReference = "0,4 ml",
            nature = SubstanceNature.ACTIVE_SUBSTANCE,
            linkNumber = 1,
        )

    @Test
    fun `keeps its substance`() {
        assertEquals(expected = "ADALIMUMAB", actual = composition().substanceName)
    }

    @Test
    fun `refuses a blank element, substance code or substance name`() {
        assertFailsWith<IllegalArgumentException> { composition(element = " ") }
        assertFailsWith<IllegalArgumentException> { composition(code = "") }
        assertFailsWith<IllegalArgumentException> { composition(name = "") }
    }
}
