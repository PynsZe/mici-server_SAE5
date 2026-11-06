package fr.univnantes.iut.info.mici.server.treatment.domain

data class Treatment(val id: TreatmentId, val name: String) {
    init {
        require(name.isNotBlank()) { "A treatment name must not be blank" }
    }
}
