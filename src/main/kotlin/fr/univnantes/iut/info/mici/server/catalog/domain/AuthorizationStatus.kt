package fr.univnantes.iut.info.mici.server.catalog.domain

/**
 * Administrative status of the marketing authorization of a medicinal product, whatever the source.
 *
 * @property code normalized code stored in the database.
 */
enum class AuthorizationStatus(val code: String) {
    /** The authorization is in force. */
    ACTIVE("active"),

    /** The authorization was repealed. */
    ABROGATED("abrogated"),

    /** The authorization is suspended. */
    SUSPENDED("suspended"),

    /** The authorization was withdrawn by the authority. */
    WITHDRAWN("withdrawn"),

    /** The authorization is archived. */
    ARCHIVED("archived"),
}
