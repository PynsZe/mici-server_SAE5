package fr.univnantes.iut.info.mici.server.catalog.domain.publication

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class CatalogFileDraftTest {

    @Test
    fun `keeps the file and its temporary place`() {
        val draft = CatalogFileDraft(file = catalogFile(), path = Path.of("catalog.db.gz.part"))

        assertEquals(expected = catalogFile(), actual = draft.file)
        assertEquals(expected = Path.of("catalog.db.gz.part"), actual = draft.path)
    }
}
