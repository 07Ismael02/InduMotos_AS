package pe.indumotos.mobile.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import pe.indumotos.mobile.domain.*

/** Pedidos de ensamblaje del backend del equipo (/api/v1/ensamblaje). Requieren conexión. */
class AssemblyRemoteRepository(private val remote: RemoteRepository) : AssemblyRepository {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override suspend fun orders(): List<AssemblyOrder> =
        json.decodeFromString(remote.send("ensamblaje", onlineOnly = true))

    override suspend fun open(id: Long): AssemblyOrder =
        json.decodeFromString(remote.send("ensamblaje/$id/vista", "{}", "POST", onlineOnly = true))

    override suspend fun history(id: Long): List<AssemblyEvent> =
        json.decodeFromString(remote.send("ensamblaje/$id/historial", onlineOnly = true))

    override suspend fun advance(id: Long, change: AssemblyChange) {
        remote.send("ensamblaje/$id/avance", json.encodeToString(change), "POST", onlineOnly = true)
    }
}
