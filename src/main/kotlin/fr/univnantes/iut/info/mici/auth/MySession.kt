package fr.univnantes.iut.info.mici.auth

import kotlinx.serialization.Serializable

@Serializable
data class MySession(val count: Int = 0)
