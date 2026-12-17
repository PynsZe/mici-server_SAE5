package fr.univnantes.iut.info.mici.server.catalog.domain

/**
 * Last marketing declaration of a presentation, whatever the source.
 *
 * @property code normalized code stored in the database.
 */
enum class PresentationMarketingStatus(val code: String) {
    /** The presentation was declared as sold. */
    DECLARED("declared"),

    /** The end of its sale was declared. */
    DISCONTINUED("discontinued"),

    /** Its sale was declared suspended. */
    SUSPENDED("suspended"),

    /** Its sale started again. */
    RESUMED("resumed"),
}
