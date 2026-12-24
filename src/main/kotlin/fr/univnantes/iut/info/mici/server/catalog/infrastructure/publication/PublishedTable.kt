package fr.univnantes.iut.info.mici.server.catalog.infrastructure.publication

import org.jetbrains.exposed.v1.jdbc.JdbcTransaction

/**
 * A table of a published file: how SQLite creates it, and how its rows are read from PostgreSQL, in the order of its
 * columns. The rows are sorted by key, so that the same catalog always gives the same content fingerprint.
 *
 * @property name name of the table in the file.
 * @property definition columns of the table, in the order of the values of each row.
 * @property rows reads the rows from the catalog of PostgreSQL; values are text, whole numbers, decimals or null.
 */
internal data class PublishedTable(
    val name: String,
    val definition: String,
    val rows: JdbcTransaction.() -> List<List<Any?>>,
)

/** catalog_info, the first table of every file, which tells what the file is. */
internal const val CATALOG_INFO_DEFINITION = "catalog_info(name TEXT NOT NULL, format INTEGER NOT NULL, " +
    "version INTEGER NOT NULL, source_updated_on TEXT, generated_at TEXT NOT NULL)"
