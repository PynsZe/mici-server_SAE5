package fr.univnantes.iut.info.mici.server.plugins

import io.ktor.server.application.Application
import java.nio.file.Path

/** Installs the plugins and the slices, given the database opened by module() in production or by the tests. */
fun Application.configureServer(database: AppDatabase, catalogFilesDirectory: Path) {
    configureForwardedHeaders()
    configureMonitoring()
    configureSerialization()
    configureResources()
    configureStatusPages()
    configureRateLimiting()
    configureRouting(database = database, catalogFilesDirectory = catalogFilesDirectory)
    configureApiDocs()
}
