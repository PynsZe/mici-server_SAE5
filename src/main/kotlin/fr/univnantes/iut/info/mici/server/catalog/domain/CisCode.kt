package fr.univnantes.iut.info.mici.server.catalog.domain

/**
 * Official code of a medicinal product (code CIS), so that it cannot be mixed up with another code.
 *
 * @property value the 8 digits of the code.
 * @throws IllegalArgumentException if [value] is not made of 8 digits.
 */
@JvmInline
value class CisCode(val value: String) {
    init {
        require(value.matches(FORMAT)) { "A CIS code has 8 digits: '$value'" }
    }

    private companion object {
        val FORMAT = Regex("[0-9]{8}")
    }
}
