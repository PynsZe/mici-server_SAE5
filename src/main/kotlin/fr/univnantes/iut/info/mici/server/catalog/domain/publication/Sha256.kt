package fr.univnantes.iut.info.mici.server.catalog.domain.publication

/**
 * SHA-256 digest, in lowercase hexadecimal, so that it cannot be mixed up with another text.
 *
 * @property value the 64 hexadecimal characters of the digest.
 * @throws IllegalArgumentException if [value] is not 64 lowercase hexadecimal characters.
 */
@JvmInline
value class Sha256(val value: String) {
    init {
        require(value.matches(FORMAT)) { "A SHA-256 digest is 64 lowercase hexadecimal characters: '$value'" }
    }

    /** Start of the digest, enough to tell apart two contents of the same version in a file name or an ETag. */
    val prefix: String get() = value.take(PREFIX_LENGTH)

    private companion object {
        const val PREFIX_LENGTH = 8
        val FORMAT = Regex("[0-9a-f]{64}")
    }
}
