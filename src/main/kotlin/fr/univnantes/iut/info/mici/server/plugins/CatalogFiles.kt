package fr.univnantes.iut.info.mici.server.plugins

import io.ktor.server.config.ApplicationConfig
import java.nio.file.Files
import java.nio.file.Path

// #41 étape 7 : lit CATALOG_FILES_DIR (application.yaml) et crée le dossier s'il manque
/**
* Reads the folder of the catalog files from the catalogFiles section of the configuration (CATALOG_FILES_DIR), and
* creates it when it is missing.
*/
fun ApplicationConfig.catalogFilesDirectory(): Path =
    Files.createDirectories(Path.of(property("catalogFiles.directory").getString()))
