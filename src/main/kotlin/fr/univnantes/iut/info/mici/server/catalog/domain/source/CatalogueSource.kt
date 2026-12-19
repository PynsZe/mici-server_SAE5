package fr.univnantes.iut.info.mici.server.catalog.domain.source

import java.time.LocalDate

/**
 * Where the catalog comes from (the BDPM today, Info Médicament later): the import reads it only through this
 * interface, so a new source does not change the import.
 */
interface CatalogueSource {
    /** Name stored in `catalog_import.source`, such as `bdpm`. */
    val name: String

    /**
     * Reads the date the source was last updated, which the license asks to show.
     *
     * @return the date published by the source, null when it is unknown.
     */
    fun updatedOn(): LocalDate?

    /**
     * Reads the medicinal products.
     *
     * @return every product the source publishes.
     */
    fun products(): Sequence<SourceProduct>

    /**
     * Reads the presentations.
     *
     * @return every presentation the source publishes.
     */
    fun presentations(): Sequence<SourcePresentation>

    /**
     * Reads the compositions.
     *
     * @return every substance of every product the source publishes.
     */
    fun compositions(): Sequence<SourceComposition>

    /**
     * Reads the generic groups.
     *
     * @return every product of every generic group the source publishes.
     */
    fun genericGroupMembers(): Sequence<SourceGenericGroupMember>

    /**
     * Reads the ATC codes.
     *
     * @return the ATC code of every product that has one in the source.
     */
    fun productAtcCodes(): Sequence<SourceProductAtc>

    /**
     * Reads the conditions of prescription and dispensing.
     *
     * @return every condition of every product, as the source writes them; none for a product without condition.
     */
    fun dispensingConditions(): Sequence<SourceDispensingCondition>

    /**
     * Computes the fingerprint of what the source publishes, to tell whether it changed since the last import.
     *
     * @return the same fingerprint as long as the content of the source does not change.
     */
    fun fingerprint(): SourceFingerprint
}
