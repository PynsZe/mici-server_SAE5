package fr.univnantes.iut.info.mici

import fr.univnantes.iut.info.mici.plugins.configureApiDocs
import fr.univnantes.iut.info.mici.plugins.configureHttp
import fr.univnantes.iut.info.mici.plugins.configureMonitoring
import fr.univnantes.iut.info.mici.plugins.configureRequestValidation
import fr.univnantes.iut.info.mici.plugins.configureResources
import fr.univnantes.iut.info.mici.plugins.configureRouting
import fr.univnantes.iut.info.mici.plugins.configureSecurity
import fr.univnantes.iut.info.mici.plugins.configureSerialization
import fr.univnantes.iut.info.mici.plugins.configureStatusPages
import io.ktor.server.application.Application

fun Application.module() {
    configureHttp()
    configureMonitoring()
    configureSerialization()
    configureSecurity()
    configureResources()
    configureStatusPages()
    configureRequestValidation()
    configureRouting()
    configureApiDocs()
}
