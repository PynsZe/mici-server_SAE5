package fr.univnantes.iut.info.mici.server.catalog.domain

/**
 * Code of a medicinal product in the ATC classification (Anatomical Therapeutic Chemical), so that it cannot be mixed
 * up with another code.
 *
 * @property value the code at level 5, such as L04AB04, or at level 4, such as A02AH.
 * @throws IllegalArgumentException if [value] is not a code of level 4 or 5.
 */
@JvmInline
value class AtcCode(val value: String) {
    init {
        require(value.matches(FORMAT)) { "An ATC code looks like L04AB04 or A02AH: '$value'" }
    }

    private companion object {
        val FORMAT = Regex("[A-Z][0-9]{2}[A-Z]{2}([0-9]{2})?")
    }
}
