package fr.univnantes.iut.info.mici.server.treatment.domain

/**
 * Treatment of the demonstration slice; a valid instance always has a name.
 *
 * @property id identifies the treatment.
 * @property name name of the treatment, never blank.
 * @throws IllegalArgumentException if [name] is blank.
 */
data class Treatment(val id: TreatmentId, val name: String) {
    init {
        require(name.isNotBlank()) { "A treatment name must not be blank" }
    }
}
