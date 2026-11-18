package fr.univnantes.iut.info.mici.server

import fr.univnantes.iut.info.mici.server.plugins.configureServer
import fr.univnantes.iut.info.mici.server.plugins.connectDatabase
import fr.univnantes.iut.info.mici.server.plugins.databaseSettings
import io.ktor.server.application.Application

/**
 * Ktor module named in application.yaml: opens the database, then installs the plugins and the slices. The server
 * stops at startup when the database is unreachable.
 */
fun Application.module() {
    configureServer(database = connectDatabase(environment.config.databaseSettings()))
}
