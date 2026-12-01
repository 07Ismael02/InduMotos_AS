package pe.indumotos.mobile.data

import kotlinx.serialization.json.Json
import pe.indumotos.mobile.domain.*

/** «Buscar motos» (/api/v1/comercial): la misma consulta que usa la web. Requiere conexión. */
class CommercialRemoteRepository(private val remote: RemoteRepository) : CommercialRepository {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun search(filter: CommercialFilter, page: Int): CommercialPage {
        val params = buildMap {
            put("marca", filter.marca)
            put("modelo", filter.modelo)
            put("color", filter.color)
            put("chasis", filter.chasis.trim())
            filter.ubicacionId?.let { put("ubicacionId", it.toString()) }
            put("pagina", page.toString())
        }
        return json.decodeFromString(remote.send("comercial/motos", params = params, onlineOnly = true))
    }

    override suspend fun options(): List<CommercialOption> =
        json.decodeFromString(remote.send("comercial/opciones", onlineOnly = true))

    override suspend fun places(): List<CommercialPlace> =
        json.decodeFromString(remote.send("comercial/ubicaciones", onlineOnly = true))
}
