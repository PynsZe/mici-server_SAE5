package fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm

import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSource
import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSourceFetcher
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path

/**
 * Fetches the BDPM from its site: reads the date of the last update on the download page, then downloads the four
 * files of the catalog into a temporary directory, deleted once used.
 *
 * @param client HTTP client that downloads, with its timeouts.
 * @param siteUrl address of the BDPM site, without a trailing slash.
 * @param temporaryParent directory in which the temporary directory of the files is created.
 * @param ioDispatcher threads that create the directory and write the files, Dispatchers.IO by default.
 */
class BdpmSourceFetcher(
    private val client: HttpClient,
    private val siteUrl: String = BDPM_SITE_URL,
    private val temporaryParent: Path = Path.of(System.getProperty("java.io.tmpdir")),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : CatalogueSourceFetcher {

    override suspend fun <T> withSource(block: suspend (CatalogueSource) -> T): T {
        val updatedOn = readBdpmUpdatedOn(download(DOWNLOAD_PAGE).bodyAsText(fallbackCharset = Charsets.UTF_8))
        val directory = withContext(ioDispatcher) { Files.createTempDirectory(temporaryParent, "bdpm-") }
        return try {
            BdpmFileNames.ALL.forEach { name ->
                val bytes = download("$FILES_PATH/$name").bodyAsBytes()
                check(bytes.isNotEmpty()) { "Download of $siteUrl$FILES_PATH/$name returned an empty file" }
                withContext(ioDispatcher) { Files.write(directory.resolve(name), bytes) }
            }
            block(BdpmCatalogueSource(directory = directory, updatedOn = updatedOn))
        } finally {
            // Not suspended, so that it also runs when the refresh is cancelled: deleting six files is quick
            directory.toFile().deleteRecursively()
        }
    }

    private suspend fun download(path: String): HttpResponse {
        val response = client.get("$siteUrl$path")
        check(response.status == HttpStatusCode.OK) { "Download of $siteUrl$path failed: HTTP ${response.status}" }
        return response
    }

    private companion object {
        const val BDPM_SITE_URL = "https://base-donnees-publique.medicaments.gouv.fr"
        const val DOWNLOAD_PAGE = "/telechargement"
        const val FILES_PATH = "/download/file"
    }
}
