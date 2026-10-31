package fr.univnantes.iut.info.mici.server.plugins

import kotlinx.serialization.Serializable

@Serializable
data class MySession(val count: Int = 0)
