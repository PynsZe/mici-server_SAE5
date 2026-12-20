package fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm

import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle

private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter
    .ofPattern(
        "dd/MM/uuuu",
    ).withResolverStyle(ResolverStyle.STRICT)

/** Formats of the values of the BDPM files. Each function throws [IllegalArgumentException] for a value it cannot read. */
internal object BdpmFormats {
    private val PRICE = Regex("[0-9]+(,[0-9]{3})*(,[0-9]+)?")

    /** An empty field means that the source gives no value. */
    fun optional(field: String): String? = field.ifBlank { null }

    /**
     * Reads a price. The BDPM uses commas for both the thousands and the decimals: `1,466,29` is 1 466.29 euros, so only
     * the last comma is the decimal separator.
     */
    fun price(field: String): BigDecimal? {
        if (field.isBlank()) return null
        require(field.matches(PRICE)) { "unreadable price '$field'" }
        val decimalComma = field.lastIndexOf(',')
        val normalized = if (decimalComma < 0) {
            field
        } else {
            val integerPart = field
                .substring(
                    startIndex = 0,
                    endIndex = decimalComma,
                ).replace(oldValue = ",", newValue = "")
            "$integerPart.${field.substring(startIndex = decimalComma + 1)}"
        }
        return requireNotNull(normalized.toBigDecimalOrNull()) { "unreadable price '$field'" }
    }

    /** Reads a reimbursement rate, written `65%` or `65 %`. */
    fun rate(field: String): Int? {
        if (field.isBlank()) return null
        val percent = field.removeSuffix("%").trim()
        return requireNotNull(percent.toIntOrNull()) { "unreadable reimbursement rate '$field'" }
    }

    /** Reads a date written `dd/MM/yyyy`. */
    fun date(field: String): LocalDate? {
        if (field.isBlank()) return null
        return try {
            LocalDate.parse(field, DATE_FORMAT)
        } catch (e: DateTimeParseException) {
            throw IllegalArgumentException("unreadable date '$field'", e)
        }
    }

    /** Reads the administration routes, separated by semicolons: `cutanée;orale`. */
    fun routes(field: String): List<String> = field.split(';').map(String::trim).filter(String::isNotEmpty)

    /** Reads a whole number that the source always gives. */
    fun integer(field: String): Int = requireNotNull(field.toIntOrNull()) { "unreadable number '$field'" }

    /** Reads a whole number that the source may leave empty. */
    fun optionalInteger(field: String): Int? = if (field.isBlank()) null else integer(field)
}
