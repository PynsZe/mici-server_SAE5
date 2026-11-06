package fr.univnantes.iut.info.mici.server.treatment.domain

import java.util.UUID

@JvmInline
value class TreatmentId(val value: UUID) {
    companion object {
        fun random() = TreatmentId(UUID.randomUUID())
    }
}
