package fr.univnantes.iut.info.mici.server.shared.infrastructure

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction

// The only way for the repositories to open a transaction: JDBC blocks, so it runs outside the threads of Ktor
suspend fun <T> Database.query(dispatcher: CoroutineDispatcher = Dispatchers.IO, block: JdbcTransaction.() -> T): T =
    withContext(dispatcher) {
        suspendTransaction(this@query) { block() }
    }
