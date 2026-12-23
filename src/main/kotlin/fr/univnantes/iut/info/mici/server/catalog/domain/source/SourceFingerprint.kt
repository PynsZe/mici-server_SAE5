package fr.univnantes.iut.info.mici.server.catalog.domain.source

/**
 * SHA-256 of the files of a source, stored with each successful import: the same fingerprint means the source did not
 * change, so the automatic import skips it.
 *
 * @property value the 64 lowercase hexadecimal digits of the SHA-256.
 * @throws IllegalArgumentException if [value] is not made of 64 lowercase hexadecimal digits.
 */
@JvmInline
value class SourceFingerprint(val value: String) {
    init {
        require(value.matches(FORMAT)) { "A source fingerprint has 64 lowercase hexadecimal digits: '$value'" }
    }

    private companion object {
        val FORMAT = Regex("[0-9a-f]{64}")
    }
}
