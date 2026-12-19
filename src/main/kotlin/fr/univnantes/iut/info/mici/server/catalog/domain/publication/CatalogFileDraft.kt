package fr.univnantes.iut.info.mici.server.catalog.domain.publication

import java.nio.file.Path

// #41 étape 3 : un fichier généré mais pas encore publié, avec son emplacement temporaire
/**
 * A catalog file just generated, not published yet: the phone cannot download it until it is published.
 *
 * @property file what the file will be once published.
 * @property path temporary place of the gzipped file, moved when it is published and deleted when it is discarded.
 */
data class CatalogFileDraft(val file: CatalogFile, val path: Path)
