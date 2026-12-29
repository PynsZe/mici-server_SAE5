package fr.univnantes.iut.info.mici.server.plugins

import fr.univnantes.iut.info.mici.server.catalog.api.catalogFileRoute
import fr.univnantes.iut.info.mici.server.catalog.api.catalogManifestRoute
import fr.univnantes.iut.info.mici.server.catalog.application.DownloadCatalogFile
import fr.univnantes.iut.info.mici.server.catalog.application.GetCatalogManifest
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.publication.ExposedCatalogFileRepository
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import java.nio.file.Path

/** Composition root: the only place where the slices get their repositories and use cases; also serves /_health. */
fun Application.configureRouting(database: AppDatabase, catalogFilesDirectory: Path) {
    val catalogFiles = ExposedCatalogFileRepository(database = database.exposed, directory = catalogFilesDirectory)

    routing {
        get("/_health") {
            if (database.isReachable()) {
                call.respondText("OK")
            } else {
                call.respondText(text = "Database unreachable", status = HttpStatusCode.ServiceUnavailable)
            }
        }

        limitedPerIp(IpLimit.REQUESTS) {
            catalogManifestRoute(getCatalogManifest = GetCatalogManifest(catalogFiles))
        }

        limitedPerIp(IpLimit.DOWNLOADS) {
            catalogFileRoute(downloadCatalogFile = DownloadCatalogFile(catalogFiles))
        }
    }
}
