package fr.univnantes.iut.info.mici.server.plugins

import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.resources.Resources

/** Installs the typed routes of Ktor Resources. */
fun Application.configureResources() {
    install(Resources)
}
