package fr.univnantes.iut.info.mici.server.shared.infrastructure

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction
import org.jetbrains.exposed.v1.jdbc.transactions.transactionManager

/**
 * Runs [block] in a transaction of this database, outside the threads of Ktor since JDBC blocks. The only way for the
 * repositories to open a transaction (architecture rule 18).
 *
 * @param T result of the block.
 * @param dispatcher threads that run the transaction, Dispatchers.IO by default.
 * @param isolation isolation level from java.sql.Connection, the one of the database by default.
 * @param block queries of the transaction, committed when it returns and rolled back when it throws.
 * @return the result of [block].
 */
suspend fun <T> Database.query(
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    isolation: Int = transactionManager.defaultIsolationLevel,
    block: JdbcTransaction.() -> T,
): T = withContext(dispatcher) {
    suspendTransaction(this@query, transactionIsolation = isolation) { block() }
}
