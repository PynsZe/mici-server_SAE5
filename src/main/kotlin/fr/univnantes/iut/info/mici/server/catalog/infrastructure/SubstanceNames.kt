package fr.univnantes.iut.info.mici.server.catalog.infrastructure

/**
 * Chooses the one name kept for a substance that the source writes in several ways, such as
 * `CHLORHYDRATE DE TRAMADOL` and `TRAMADOL (CHLORHYDRATE DE)`: the most frequent name, then on a tie the name without
 * parentheses, then the first in the order of the character codes (close to the alphabetical order, but accented
 * letters come after Z). Two imports of the same source thus keep the same name.
 *
 * @param nameCounts each name of the substance, with the number of composition lines that use it; never empty.
 * @return the name to store.
 */
internal fun preferredSubstanceName(nameCounts: Map<String, Int>): String {
    require(nameCounts.isNotEmpty()) { "a substance needs at least one name" }
    return nameCounts.entries
        .minWith(
            compareByDescending<Map.Entry<String, Int>> { it.value }
                .thenBy { '(' in it.key }
                .thenBy { it.key },
        ).key
}
