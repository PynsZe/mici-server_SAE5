package fr.univnantes.iut.info.mici.server.catalog.domain.source

import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SourceDispensingConditionTest {

    @Test
    fun `keeps the product and the text of its condition`() {
        val condition = SourceDispensingCondition(cisCode = CisCode("60234100"), label = "liste I")

        assertEquals(expected = "60234100" to "liste I", actual = condition.cisCode.value to condition.label)
    }

    @Test
    fun `refuses a blank condition`() {
        assertFailsWith<IllegalArgumentException> {
            SourceDispensingCondition(cisCode = CisCode("60234100"), label = " ")
        }
    }
}
