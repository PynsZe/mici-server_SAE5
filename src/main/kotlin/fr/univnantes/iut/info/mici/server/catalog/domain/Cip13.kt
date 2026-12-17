package fr.univnantes.iut.info.mici.server.catalog.domain

/**
 * Official code of a presentation, the box sold in pharmacies (code CIP13).
 *
 * @property value the 13 digits of the code.
 * @throws IllegalArgumentException if [value] is not made of 13 digits.
 */
@JvmInline
value class Cip13(val value: String) {
    init {
        require(value.matches(FORMAT)) { "A CIP13 code has 13 digits: '$value'" }
    }

    private companion object {
        val FORMAT = Regex("[0-9]{13}")
    }
}
