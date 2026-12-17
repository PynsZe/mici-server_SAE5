package fr.univnantes.iut.info.mici.server.plugins

import io.ktor.server.application.Application

/** Installs the plugins and the slices, given the database opened by module() in production or by the tests. */
fun Application.configureServer(database: AppDatabase) {
    configureForwardedHeaders()
    configureMonitoring()
    configureSerialization()
    configureResources()
    configureStatusPages()
    configureRequestValidation()
    configureRateLimiting()
    configureRouting(database)
    configureApiDocs()
}
