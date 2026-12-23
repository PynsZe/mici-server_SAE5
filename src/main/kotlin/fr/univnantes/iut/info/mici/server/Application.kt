package fr.univnantes.iut.info.mici.server

import fr.univnantes.iut.info.mici.server.plugins.catalogFilesDirectory
import fr.univnantes.iut.info.mici.server.plugins.catalogRefreshSettings
import fr.univnantes.iut.info.mici.server.plugins.configureServer
import fr.univnantes.iut.info.mici.server.plugins.connectDatabase
import fr.univnantes.iut.info.mici.server.plugins.databaseSettings
import fr.univnantes.iut.info.mici.server.plugins.scheduleCatalogRefresh
import io.ktor.server.application.Application

/**
 * Ktor module named in application.yaml: opens the database, installs the plugins and the slices, then starts the
 * automatic refresh of the catalog and of its files unless it is off. The server stops at startup when the database is
 * unreachable.
 */
fun Application.module() {
    val database = connectDatabase(environment.config.databaseSettings())
    configureServer(database = database)
    environment.config.catalogRefreshSettings()?.let { settings ->
        scheduleCatalogRefresh(
            database = database,
            settings = settings,
            filesDirectory = environment.config.catalogFilesDirectory(),
        )
    }
}
