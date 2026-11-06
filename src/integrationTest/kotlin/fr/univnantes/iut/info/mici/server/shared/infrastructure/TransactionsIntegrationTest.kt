package fr.univnantes.iut.info.mici.server.shared.infrastructure

import fr.univnantes.iut.info.mici.server.testing.IntegrationDatabase
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.BeforeEach
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TransactionsIntegrationTest {

    @BeforeEach
    fun resetDatabase() {
        IntegrationDatabase.reset()
    }

    @Test
    fun `query runs the statement in a transaction`() = runBlocking {
        val result = IntegrationDatabase.connect().query {
            exec("SELECT 1") { resultSet -> resultSet.takeIf { it.next() }?.getInt(1) }
        }
        assertEquals(expected = 1, actual = result)
    }

    @Test
    fun `query runs outside the calling thread, on the IO dispatcher`() = runBlocking {
        val caller = Thread.currentThread().name
        val worker = IntegrationDatabase.connect().query { Thread.currentThread().name }
        assertTrue(worker != caller && worker.startsWith("DefaultDispatcher-worker"), "query ran on $worker")
    }
}
