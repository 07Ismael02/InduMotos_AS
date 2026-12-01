package pe.indumotos.mobile

import com.sun.net.httpserver.HttpServer
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import java.net.InetSocketAddress
import kotlin.test.*
import pe.indumotos.mobile.data.*
import pe.indumotos.mobile.domain.*

/** Contrato HTTP con /api/v1/ensamblaje del backend del equipo (EnsamblajeController). */
class AssemblyHttpTest {
    private class Fixture(val advanceStatus: Int = 200, val advanceBody: String = "") : AutoCloseable {
        val client = createHttpClient(OkHttp.create())
        val remote = RemoteRepository(client)
        val repo = AssemblyRemoteRepository(remote)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val origin = "http://127.0.0.1:${server.address.port}"
        val calls = mutableListOf<String>()
        var sentChange: JsonObject? = null
        private val pedido = """{"id":7,"motocicletaId":41,"marca":"Honda","modelo":"CB 190R","color":"Rojo",
            "chasis":"LXDM26B0000000041","mecanico":"JORGE FLORES DÍAZ","estado":"EN_PROCESO","observacion":"Revisar espejos",
            "solicitante":"lcastro","fecha":"2026-11-30T15:00:00Z","reposicionId":null,
            "actualizadoEn":"2026-11-30T15:10:00.123456Z","vistoPor":"jflores","vistoEn":"2026-11-30T15:05:00Z"}"""

        init {
            server.createContext("/api/v1") { e ->
                val path = e.requestURI.path.removePrefix("/api/v1/")
                calls += "${e.requestMethod} $path"
                val (status, body) = when (path) {
                    "auth/login" -> 200 to """{"accessToken":"token-ficticio-solo-test","expiresIn":900}"""
                    "auth/me" -> 200 to """{"usuarioId":9,"nombreUsuario":"jflores","rolCodigo":"ENSAMBLAJE","permisos":[{"codigo":"PREPARACION_ACTUALIZAR","permitido":true}]}"""
                    "auth/perfil" -> 200 to """{"debeCambiarClave":false}"""
                    "ensamblaje" -> 200 to "[$pedido]"
                    "ensamblaje/7/vista" -> 200 to pedido
                    "ensamblaje/7/historial" -> 200 to """[{"estado":"PENDIENTE","actor":"lcastro","motivo":null,"fecha":"2026-11-30T15:00:00Z"},
                        {"estado":"EN_PROCESO","actor":"jflores","motivo":null,"fecha":"2026-11-30T15:10:00Z"}]"""
                    "ensamblaje/7/avance" -> {
                        sentChange = Json.parseToJsonElement(e.requestBody.readBytes().decodeToString()).jsonObject
                        advanceStatus to advanceBody
                    }
                    else -> 404 to "{}"
                }
                val bytes = body.toByteArray()
                e.responseHeaders.add("Content-Type", "application/json")
                e.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
                if (bytes.isNotEmpty()) e.responseBody.use { it.write(bytes) } else e.close()
            }
            server.start()
        }

        override fun close() {
            server.stop(0)
            client.close()
        }
    }

    @Test
    fun readsOrdersOpensThemAndLoadsHistory() = runTest {
        Fixture().use { f ->
            f.remote.login(f.origin, "jflores", "solo-test")
            val orders = f.repo.orders()
            assertEquals("LXDM26B0000000041", orders.single().chasis)
            assertEquals("EN_PROCESO", f.repo.open(7).estado)
            assertEquals(listOf("PENDIENTE", "EN_PROCESO"), f.repo.history(7).map { it.estado })
            assertTrue("POST ensamblaje/7/vista" in f.calls, "abrir el pedido lo marca como visto")
        }
    }

    @Test
    fun advanceSendsTheFieldsTheServerExpects() = runTest {
        Fixture().use { f ->
            f.remote.login(f.origin, "jflores", "solo-test")
            f.repo.advance(7, AssemblyChange("TERMINADO", "EN_PROCESO", "2026-11-30T15:10:00.123456Z", true, ""))
            val sent = f.sentChange!!
            assertEquals("TERMINADO", sent["estado"]!!.jsonPrimitive.content)
            assertEquals("EN_PROCESO", sent["estadoEsperado"]!!.jsonPrimitive.content)
            assertEquals("2026-11-30T15:10:00.123456Z", sent["actualizadoEn"]!!.jsonPrimitive.content)
            assertEquals(true, sent["confirmarTerminada"]!!.jsonPrimitive.boolean)
            assertEquals("", sent["motivo"]!!.jsonPrimitive.content)
        }
    }

    @Test
    fun conflictKeepsTheServerReason() = runTest {
        val reason = "Otra persona cambió este pedido. Revisa su estado actual."
        Fixture(advanceStatus = 409, advanceBody = """{"error":"$reason"}""").use { f ->
            f.remote.login(f.origin, "jflores", "solo-test")
            val e = assertFailsWith<AppException> {
                f.repo.advance(7, AssemblyChange("TERMINADO", "EN_PROCESO", null, true, ""))
            }
            assertEquals(reason, e.message)
        }
    }
}
