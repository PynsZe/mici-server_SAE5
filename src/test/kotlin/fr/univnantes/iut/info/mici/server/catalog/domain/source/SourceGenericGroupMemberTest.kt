package fr.univnantes.iut.info.mici.server.catalog.domain.source

import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SourceGenericGroupMemberTest {

    private fun member(code: String = "1234", label: String = "MESALAZINE 500 mg", type: Int = 1) =
        SourceGenericGroupMember(
            groupCode = code,
            groupLabel = label,
            cisCode = CisCode("60234100"),
            genericType = type,
            sortOrder = 2,
        )

    @Test
    fun `accepts the generic types 0 to 4`() {
        assertEquals(expected = (0..4).toList(), actual = (0..4).map { member(type = it).genericType })
    }

    @Test
    fun `refuses a generic type outside 0 to 4`() {
        listOf(-1, 5).forEach { type ->
            assertFailsWith<IllegalArgumentException>(message = "$type") { member(type = type) }
        }
    }

    @Test
    fun `refuses a blank group code or label`() {
        assertFailsWith<IllegalArgumentException> { member(code = "") }
        assertFailsWith<IllegalArgumentException> { member(label = " ") }
    }
}
