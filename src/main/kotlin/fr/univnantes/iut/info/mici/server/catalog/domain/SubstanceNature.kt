package fr.univnantes.iut.info.mici.server.catalog.domain

/**
 * Role of a substance in the composition of a medicinal product.
 *
 * @property code code stored in the database, the one of the source.
 */
enum class SubstanceNature(val code: String) {
    /** Active substance. */
    ACTIVE_SUBSTANCE("SA"),

    /** Therapeutic fraction, the part of an active substance that acts. */
    THERAPEUTIC_FRACTION("FT"),
}
