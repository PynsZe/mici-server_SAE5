package fr.univnantes.iut.info.mici.server.treatment.domain

interface TreatmentRepository {
    fun save(treatment: Treatment)

    fun findAll(): List<Treatment>
}
