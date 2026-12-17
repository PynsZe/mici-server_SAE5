package fr.univnantes.iut.info.mici.server.plugins

import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.forwardedheaders.XForwardedHeaders

/**
 * Reads the IP address of the caller from the last value of X-Forwarded-For, the one the reverse proxy adds, only when
 * proxy.trusted is true. Otherwise the header is ignored: any client could write it to change its address at each
 * request, and escape the limit per IP address.
 */
fun Application.configureForwardedHeaders() {
    val isTrusted = environment.config.propertyOrNull("proxy.trusted")?.run { getString().toBooleanStrict() }
    if (isTrusted != true) return
    install(XForwardedHeaders) {
        useLastProxy()
    }
}
