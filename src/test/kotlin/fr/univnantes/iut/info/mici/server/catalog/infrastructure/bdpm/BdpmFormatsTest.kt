package fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class BdpmFormatsTest {

    @Test
    fun `reads a price with a decimal comma`() {
        assertEquals(expected = "24.34".toBigDecimal(), actual = BdpmFormats.price("24,34"))
    }

    @Test
    fun `reads a price with commas for the thousands, where only the last comma is the decimal one`() {
        assertEquals(expected = "1466.29".toBigDecimal(), actual = BdpmFormats.price("1,466,29"))
        assertEquals(expected = "1234567.89".toBigDecimal(), actual = BdpmFormats.price("1,234,567,89"))
    }

    @Test
    fun `reads a price without decimals`() {
        assertEquals(expected = "12".toBigDecimal(), actual = BdpmFormats.price("12"))
    }

    @Test
    fun `reads no price from an empty field`() {
        assertNull(BdpmFormats.price(""))
    }

    @Test
    fun `refuses an unreadable price`() {
        listOf("abc", "12.50", "1,2,3", ",50", "12,").forEach { price ->
            assertFailsWith<IllegalArgumentException>(message = price) { BdpmFormats.price(price) }
        }
    }

    @Test
    fun `reads a rate written with or without a space before the percent sign`() {
        assertEquals(expected = listOf(65, 65, 100), actual = listOf("65%", "65 %", "100%").map(BdpmFormats::rate))
    }

    @Test
    fun `reads no rate from an empty field, and refuses an unreadable one`() {
        assertNull(BdpmFormats.rate(""))
        assertFailsWith<IllegalArgumentException> { BdpmFormats.rate("soixante %") }
    }

    @Test
    fun `reads a date written day, month, year`() {
        assertEquals(expected = LocalDate.of(2003, 9, 8), actual = BdpmFormats.date("08/09/2003"))
    }

    @Test
    fun `reads no date from an empty field, and refuses a date that does not exist`() {
        assertNull(BdpmFormats.date(""))
        listOf("31/02/2020", "2020-01-01", "8/9/2003").forEach { date ->
            assertFailsWith<IllegalArgumentException>(message = date) { BdpmFormats.date(date) }
        }
    }

    @Test
    fun `reads the routes separated by semicolons`() {
        assertEquals(expected = listOf("cutanée", "orale"), actual = BdpmFormats.routes("cutanée; orale;"))
        assertEquals(expected = emptyList(), actual = BdpmFormats.routes(""))
    }

    @Test
    fun `reads an empty field as no value`() {
        assertNull(BdpmFormats.optional(""))
        assertEquals(expected = "40 mg", actual = BdpmFormats.optional("40 mg"))
    }

    @Test
    fun `reads whole numbers, optional or not`() {
        assertEquals(expected = 17, actual = BdpmFormats.integer("17"))
        assertNull(BdpmFormats.optionalInteger(""))
        assertFailsWith<IllegalArgumentException> { BdpmFormats.integer("") }
    }
}
