package fr.univnantes.iut.info.mici.server.testing

import fr.univnantes.iut.info.mici.server.plugins.AppDatabase
import fr.univnantes.iut.info.mici.server.plugins.DatabaseSettings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import org.jetbrains.exposed.v1.jdbc.Database
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.seconds

// Exposed only connects on the first query: the tests that do not query never reach the address
fun databaseAt(url: String, ioDispatcher: CoroutineDispatcher = Dispatchers.IO): AppDatabase {
    val settings = DatabaseSettings(url = url, user = "test", password = "test")
    val exposed = Database.connect(
        url = url,
        driver = "org.postgresql.Driver",
        user = settings.user,
        password = settings.password,
    )
    return AppDatabase(exposed = exposed, settings = settings, ioDispatcher = ioDispatcher)
}

// Nothing listens on port 1 of the loopback address: connections are refused at once
fun unreachableDatabase(ioDispatcher: CoroutineDispatcher = Dispatchers.IO): AppDatabase =
    databaseAt("jdbc:postgresql://127.0.0.1:1/unreachable", ioDispatcher)

// Accepts connections on the loopback address and never answers, like a frozen PostgreSQL (docker compose pause)
class FrozenDatabase : AutoCloseable {
    private val server = ServerSocket(0, 0, InetAddress.getLoopbackAddress())
    private val connections: MutableList<Socket> = Collections.synchronizedList(mutableListOf())

    val acceptedConnections: Int get() = connections.size

    init {
        thread(isDaemon = true) { runCatching { while (true) connections += server.accept() } }
    }

    fun database(): AppDatabase = databaseAt("jdbc:postgresql://127.0.0.1:${server.localPort}/frozen")

    override fun close() {
        server.close()
        synchronized(connections) { connections.forEach(Socket::close) }
    }
}

// Its only thread is blocked for a while: no thread is free when /_health starts its check
class BusyDispatcher : AutoCloseable {
    private val executor = Executors.newSingleThreadExecutor()

    val dispatcher: CoroutineDispatcher = executor.asCoroutineDispatcher()

    init {
        executor.execute { Thread.sleep(BUSY_FOR.inWholeMilliseconds) }
    }

    override fun close() {
        executor.shutdownNow()
    }

    private companion object {
        val BUSY_FOR = 4.seconds
    }
}
