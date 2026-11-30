package fr.univnantes.iut.info.mici.server.plugins

import io.ktor.http.ContentType
import io.ktor.openapi.OpenApiInfo
import io.ktor.server.application.Application
import io.ktor.server.plugins.swagger.swaggerUI
import io.ktor.server.routing.openapi.OpenApiDocSource
import io.ktor.server.routing.routing
import io.ktor.server.routing.routingRoot
import java.util.Properties

private const val SWAGGER_PATH = "/swagger"
private const val SPECIFICATION_FILE = "openapi.json"
private val TECHNICAL_PATHS = listOf("/_health")

/** Serves the Swagger page and the OpenAPI specification, without the technical routes, unless apiDocs.enabled is false. */
fun Application.configureApiDocs() {
    val isEnabled = environment.config.propertyOrNull("apiDocs.enabled")?.run { getString().toBooleanStrict() }
    if (isEnabled == false) return
    val buildInfo = Properties().apply {
        Application::class.java.getResourceAsStream("/build-info.properties")?.use(::load)
    }
    routing {
        swaggerUI(SWAGGER_PATH) {
            info = OpenApiInfo(
                title = buildInfo.getProperty("name", "unknown"),
                version = buildInfo.getProperty("version", "unknown"),
            )
            remotePath = SPECIFICATION_FILE
            source = OpenApiDocSource.Routing(
                contentType = ContentType.Application.Json,
                routes = {
                    routingRoot.descendants().filterNot { route ->
                        TECHNICAL_PATHS.any { route.toString().startsWith("$it/") }
                    }
                },
            )
        }
    }
}
