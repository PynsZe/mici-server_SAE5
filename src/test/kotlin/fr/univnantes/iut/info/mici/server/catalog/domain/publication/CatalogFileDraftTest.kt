package fr.univnantes.iut.info.mici.server.catalog.domain.publication

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

// #41 étape 3 : test du domaine (règle Konsist 12 : chaque classe du domaine a sa classe XxxTest)
class CatalogFileDraftTest {

    @Test
    fun `keeps the file and its temporary place`() {
        val draft = CatalogFileDraft(file = catalogFile(), path = Path.of("catalog.db.gz.part"))

        assertEquals(expected = catalogFile(), actual = draft.file)
        assertEquals(expected = Path.of("catalog.db.gz.part"), actual = draft.path)
    }
}
