package fr.univnantes.iut.info.mici.server.catalog.domain

/**
 * Whether a medicinal product is sold, whatever the source.
 *
 * @property code normalized code stored in the database.
 */
enum class ProductMarketingStatus(val code: String) {
    /** The product is sold. */
    MARKETED("marketed"),

    /** The product is not sold. */
    NOT_MARKETED("not_marketed"),
}
