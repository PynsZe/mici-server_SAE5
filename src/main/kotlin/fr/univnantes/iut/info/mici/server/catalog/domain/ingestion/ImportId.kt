package fr.univnantes.iut.info.mici.server.catalog.domain.ingestion

/**
 * Identifier of an import of the catalog, so that it cannot be mixed up with another kind of id.
 *
 * @property value identifier given by the database to the import.
 */
@JvmInline
value class ImportId(val value: Long)
