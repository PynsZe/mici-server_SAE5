package fr.univnantes.iut.info.mici.server.treatment.domain

/** Stored treatments. */
interface TreatmentRepository {
    /**
     * Saves a treatment.
     *
     * @param treatment treatment to save.
     */
    fun save(treatment: Treatment)

    /**
     * Reads every saved treatment.
     *
     * @return the saved treatments, empty when none is saved.
     */
    fun findAll(): List<Treatment>
}
