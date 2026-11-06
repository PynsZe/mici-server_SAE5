package fr.univnantes.iut.info.mici.server.plugins

import io.ktor.server.application.Application

// The plugins and the slices, given the database opened by module() in production
fun Application.configureServer(database: AppDatabase) {
    configureHttp()
    configureMonitoring()
    configureSerialization()
    configureSecurity()
    configureResources()
    configureStatusPages()
    configureRequestValidation()
    configureRouting(database)
    configureApiDocs()
}
