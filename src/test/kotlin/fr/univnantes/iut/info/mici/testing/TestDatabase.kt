package fr.univnantes.iut.info.mici.testing

import fr.univnantes.iut.info.mici.plugins.AppDatabase
import fr.univnantes.iut.info.mici.plugins.DatabaseSettings
import org.jetbrains.exposed.v1.jdbc.Database
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

// Exposed only connects on the first query: the tests that do not query never reach the address
fun databaseAt(url: String): AppDatabase {
    val settings = DatabaseSettings(url = url, user = "test", password = "test")
    val exposed = Database.connect(
        url = url,
        driver = "org.postgresql.Driver",
        user = settings.user,
        password = settings.password,
    )
    return AppDatabase(exposed = exposed, settings = settings)
}

// Nothing listens on port 1: connections are refused at once
fun unreachableDatabase(): AppDatabase = databaseAt("jdbc:postgresql://localhost:1/unreachable")

// Accepts connections and never answers, like a frozen PostgreSQL (docker compose pause)
fun frozenDatabase(): AppDatabase {
    // Open until the end of the test run, like the database it imitates
    @Suppress("MissingUseCall")
    val server = ServerSocket(0)
    val connections = mutableListOf<Socket>()
    thread(isDaemon = true) { while (true) connections += server.accept() }
    return databaseAt("jdbc:postgresql://localhost:${server.localPort}/frozen")
}
