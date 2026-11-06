package fr.univnantes.iut.info.mici.server

import fr.univnantes.iut.info.mici.server.plugins.configureServer
import fr.univnantes.iut.info.mici.server.plugins.connectDatabase
import fr.univnantes.iut.info.mici.server.plugins.databaseSettings
import io.ktor.server.application.Application

fun Application.module() {
    configureServer(database = connectDatabase(environment.config.databaseSettings()))
}
