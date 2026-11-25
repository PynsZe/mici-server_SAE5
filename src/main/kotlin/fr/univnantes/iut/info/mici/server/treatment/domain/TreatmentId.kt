package fr.univnantes.iut.info.mici.server.treatment.domain

import java.util.UUID

/**
 * Identifier of a [Treatment], so that it cannot be mixed up with another kind of id.
 *
 * @property value random UUID.
 */
@JvmInline
value class TreatmentId(val value: UUID) {
    companion object {
        /**
         * Creates a new identifier.
         *
         * @return an identifier with a random UUID, different from every other one.
         */
        fun random(): TreatmentId = TreatmentId(UUID.randomUUID())
    }
}
