package fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm

import java.time.LocalDate

private val UPDATED_ON = Regex("""Dernière\s+mise\s+à\s+jour\s+le\s+(\d{2}/\d{2}/\d{4})""")

/**
 * Reads the date of the last update of the BDPM, from the banner of its download page: `Dernière mise à jour le
 * 30/11/2026`. The licence asks to show this date; the files do not contain it, and their downloads have no
 * `Last-Modified` header.
 *
 * @throws IllegalStateException if the page has no such banner or its date cannot be read, for instance after a change
 * of the site: the import then stops rather than show a wrong date.
 */
internal fun readBdpmUpdatedOn(html: String): LocalDate {
    val date = checkNotNull(UPDATED_ON.find(html)) { "The BDPM download page has no update date" }.groupValues[1]
    return try {
        checkNotNull(BdpmFormats.date(date))
    } catch (e: IllegalArgumentException) {
        throw IllegalStateException("The BDPM download page has an unreadable update date: '$date'", e)
    }
}
