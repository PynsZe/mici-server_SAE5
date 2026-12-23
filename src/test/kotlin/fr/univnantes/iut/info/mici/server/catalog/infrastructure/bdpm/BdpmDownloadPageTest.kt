package fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BdpmDownloadPageTest {

    @Test
    fun `reads the date of the banner, written on its own lines as on the site`() {
        assertEquals(expected = LocalDate.of(2026, 11, 30), actual = readBdpmUpdatedOn(page(banner = BANNER)))
    }

    @Test
    fun `reads the banner, not the dates of the files`() {
        val page = page(banner = BANNER) + "<span>(Date de mise à jour : 17/12/2026, 4062 Ko)</span>"

        assertEquals(expected = LocalDate.of(2026, 11, 30), actual = readBdpmUpdatedOn(page))
    }

    @Test
    fun `fails when the page has no banner`() {
        val error = assertFailsWith<IllegalStateException> { readBdpmUpdatedOn(page(banner = "")) }

        assertEquals(expected = "The BDPM download page has no update date", actual = error.message)
    }

    @Test
    fun `fails when the date of the banner does not exist`() {
        assertFailsWith<IllegalStateException> {
            readBdpmUpdatedOn(page(banner = "Dernière mise à jour le 31/02/2026"))
        }
    }

    // Markup of the download page around the banner, on 17/12/2026
    private fun page(banner: String) = """
        <div class="fr-header__tools">
            <p>
              $banner
            </p>
          </div>
    """.trimIndent()

    private companion object {
        const val BANNER = "Dernière mise à jour le 30/11/2026"
    }
}
