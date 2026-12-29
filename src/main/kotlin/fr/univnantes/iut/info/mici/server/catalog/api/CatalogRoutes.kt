package fr.univnantes.iut.info.mici.server.catalog.api

import fr.univnantes.iut.info.mici.server.catalog.application.DownloadCatalogFile
import fr.univnantes.iut.info.mici.server.catalog.application.GetCatalogManifest
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.http.content.LocalPathContent
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.openapi.describe
import io.ktor.server.routing.route
import io.ktor.server.util.getOrFail
import io.ktor.utils.io.ExperimentalKtorApi

/**
 * Prefix of the catalog routes, also in the download path of each file of the manifest: its version is the format of
 * the files (docs/api-catalog.md, « Fichiers publiés »).
 */
internal const val CATALOG_PATH = "/catalog/v${CatalogFile.FILE_FORMAT}"

// The name of a file holds its version, so its content never changes: a cache keeps it for a year
private const val FILE_CACHE_CONTROL = "public, max-age=31536000, immutable"

/**
 * Serves GET /catalog/v1/manifest, the list of the published files. A cache must check the manifest with the server
 * before each use (no-cache). Put under the requests limit per IP address by plugins/Routing.kt.
 *
 * @param getCatalogManifest reads the published files.
 */
// Ignore the detekt LabeledExpression rule because return@get is the idiomatic early return in a Ktor route
@Suppress("LabeledExpression")
@OptIn(ExperimentalKtorApi::class)
fun Route.catalogManifestRoute(getCatalogManifest: GetCatalogManifest) {
    route(CATALOG_PATH) {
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

/**
 * Serves GET /catalog/v1/files/{fileName}, one published catalog file. A cache may keep it for a year without asking
 * the server again (immutable). Put under the downloads limit per IP address by plugins/Routing.kt.
 *
 * @param downloadCatalogFile finds the published file that has the name received.
 */
// Ignore the detekt LabeledExpression rule because return@get is the idiomatic early return in a Ktor route
@Suppress("LabeledExpression")
@OptIn(ExperimentalKtorApi::class)
fun Route.catalogFileRoute(downloadCatalogFile: DownloadCatalogFile) {
    route(CATALOG_PATH) {
        get("/files/{fileName}") {
            val filePath = downloadCatalogFile(call.parameters.getOrFail("fileName"))
                ?: return@get call.respondText(
                    text = "No published catalog file has this name",
                    status = HttpStatusCode.NotFound,
                )

            call.response.header(name = HttpHeaders.CacheControl, value = FILE_CACHE_CONTROL)
            call.respond(LocalPathContent(filePath, ContentType.Application.GZip))
        }.describe {
            summary = "Downloads a published catalog file."
            operationId = "downloadCatalogFile"
            tag("catalog")
            responses {
                HttpStatusCode.OK {
                    description = "The gzipped catalog file."
                    ContentType.Application.GZip()
                }
                HttpStatusCode.NotFound {
                    description = "No published file has this name."
                    ContentType.Text.Plain()
                }
            }
        }
    }
}
