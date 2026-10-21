package fr.univnantes.iut.info.mici

import fr.univnantes.iut.info.mici.plugins.configureServer
import fr.univnantes.iut.info.mici.plugins.connectDatabase
import fr.univnantes.iut.info.mici.plugins.databaseSettings
import io.ktor.server.application.Application

fun Application.module() {
    configureServer(database = connectDatabase(environment.config.databaseSettings()))
}
