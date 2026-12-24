package fr.univnantes.iut.info.mici.server.catalog.api

import fr.univnantes.iut.info.mici.server.catalog.application.GetCatalogManifest
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.openapi.describe
import io.ktor.server.routing.route
import io.ktor.utils.io.ExperimentalKtorApi

/**
 * Serves the routes of the catalog under /catalog/v1: GET /manifest lists the published files. A cache must check
 * the manifest with the server before each use (no-cache).
 *
 * @param getCatalogManifest reads the published files.
 */
// Ignore the detekt LabeledExpression rule because return@get is the idiomatic early return in a Ktor route
@Suppress("LabeledExpression")
@OptIn(ExperimentalKtorApi::class)
fun Route.catalogRoutes(getCatalogManifest: GetCatalogManifest) {
    route("/catalog/v1") {
        get("/manifest") {
            val manifest = getCatalogManifest()
                ?: return@get call.respondText(
                    text = "No catalog file is generated yet",
                    status = HttpStatusCode.ServiceUnavailable,
                )

            val etag = "\"${manifest.etag}\""
            call.response.header(name = HttpHeaders.CacheControl, value = "no-cache")
            call.response.header(name = HttpHeaders.ETag, value = etag)
            if (call.request.headers[HttpHeaders.IfNoneMatch] == etag) {
                call.respond(HttpStatusCode.NotModified)
            } else {
                call.respond(manifest.toResponse())
            }
        }.describe {
            summary = "Lists the published catalog files, with their version."
            operationId = "getCatalogManifest"
            tag("catalog")
            responses {
                HttpStatusCode.ServiceUnavailable {
                    description = "No catalog file is generated yet."
                    ContentType.Text.Plain()
                }
            }
        }
    }
}
