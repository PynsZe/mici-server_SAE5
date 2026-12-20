package fr.univnantes.iut.info.mici.server.catalog.domain.source

import fr.univnantes.iut.info.mici.server.catalog.domain.AtcCode
import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode
import kotlin.test.Test
import kotlin.test.assertEquals

class SourceProductAtcTest {

    @Test
    fun `keeps the product and its ATC code`() {
        val productAtc = SourceProductAtc(cisCode = CisCode("60234100"), atcCode = AtcCode("L04AB04"))

        assertEquals(expected = "60234100" to "L04AB04", actual = productAtc.cisCode.value to productAtc.atcCode.value)
    }
}
