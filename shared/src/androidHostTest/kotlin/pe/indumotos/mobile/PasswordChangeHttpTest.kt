package pe.indumotos.mobile

import com.sun.net.httpserver.HttpServer
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import java.net.InetSocketAddress
import kotlin.test.*
import pe.indumotos.mobile.data.*
import pe.indumotos.mobile.domain.*

/**
 * Contrato HTTP del cambio de contraseña temporal con el backend del equipo:
 * GET /auth/perfil (debeCambiarClave) y PUT /auth/perfil/clave {claveActual, claveNueva} → 204.
 */
class PasswordChangeHttpTest {
    private class Fixture(
        val mustChange: Boolean,
        val mode: String = "TRABAJADOR",
        val changeStatus: Int = 204,
        val changeBody: String = "",
        val recoveryStatus: Int = 202,
        val recoveryBody: String = "{}"
    ) : AutoCloseable {
        var sentRecovery: JsonObject? = null
        var recoveryAuthorization: String? = null
        val client = createHttpClient(OkHttp.create())
        val remote = RemoteRepository(client)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val origin = "http://127.0.0.1:${server.address.port}"
        var sentChange: JsonObject? = null
        var changeAuthorization: String? = null

        init {
            server.createContext("/api/v1") { e ->
                val path = e.requestURI.path.removePrefix("/api/v1/")
                val (status, body) = when (path) {
                    "auth/login" -> 200 to """{"accessToken":"token-ficticio-solo-test","expiresIn":900}"""
                    "auth/me" -> 200 to """{"usuarioId":4,"nombreUsuario":"psalazar","rolCodigo":"ALMACEN","modo":"$mode","permisos":[{"codigo":"INVENTARIO_CONSULTAR","permitido":true}]}"""
                    "auth/perfil" -> 200 to """{"nombreUsuario":"psalazar","debeCambiarClave":$mustChange}"""
                    "auth/perfil/clave" -> {
                        sentChange = Json.parseToJsonElement(e.requestBody.readBytes().decodeToString()).jsonObject
                        changeAuthorization = e.requestHeaders.getFirst("Authorization")
                        changeStatus to changeBody
                    }
                    "auth/recuperacion/solicitar" -> {
                        sentRecovery = Json.parseToJsonElement(e.requestBody.readBytes().decodeToString()).jsonObject
                        recoveryAuthorization = e.requestHeaders.getFirst("Authorization")
                        recoveryStatus to recoveryBody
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
    fun temporaryPasswordIsDetectedAfterLogin() = runTest {
        Fixture(mustChange = true).use { f ->
            f.remote.login(f.origin, "psalazar", "solo-test")
            assertTrue(f.remote.passwordChangePending())
        }
    }

    @Test
    fun regularPasswordDoesNotAskForAChange() = runTest {
        Fixture(mustChange = false).use { f ->
            f.remote.login(f.origin, "psalazar", "solo-test")
            assertFalse(f.remote.passwordChangePending())
        }
    }

    @Test
    fun sharedScreenAccountIsNeverAskedToChange() = runTest {
        Fixture(mustChange = true, mode = "PANTALLA").use { f ->
            f.remote.login(f.origin, "vitrina.ate", "solo-test")
            assertFalse(f.remote.passwordChangePending())
        }
    }

    @Test
    fun changeSendsTheWebFieldsWithTheSessionToken() = runTest {
        Fixture(mustChange = true).use { f ->
            f.remote.login(f.origin, "psalazar", "solo-test")
            f.remote.changePassword("Temporal-1234", "Recepcion-2026!")
            assertEquals("Temporal-1234", f.sentChange!!["claveActual"]!!.jsonPrimitive.content)
            assertEquals("Recepcion-2026!", f.sentChange!!["claveNueva"]!!.jsonPrimitive.content)
            assertEquals("Bearer token-ficticio-solo-test", f.changeAuthorization)
            assertFalse(f.remote.passwordChangePending())
        }
    }

    @Test
    fun expiredTemporaryPasswordShowsTheServerReason() = runTest {
        val reason = "Tu contraseña temporal venció. Pide a Administración que te asigne una nueva."
        Fixture(mustChange = true, changeStatus = 403, changeBody = """{"error":"$reason"}""").use { f ->
            f.remote.login(f.origin, "psalazar", "solo-test")
            val e = assertFailsWith<PasswordChangeRejected> { f.remote.changePassword("Temporal-1234", "Recepcion-2026!") }
            assertEquals(reason, e.message)
            assertTrue(f.remote.passwordChangePending())
        }
    }

    @Test
    fun recoveryRequestIsPublicAndReturnsTheServerMessage() = runTest {
        val message = "Si tu usuario y tu documento son correctos, tu solicitud llegó a Administración."
        Fixture(mustChange = false, recoveryStatus = 202, recoveryBody = """{"mensaje":"$message"}""").use { f ->
            assertEquals(message, f.remote.requestAccessRecovery(f.origin, " psalazar ", " 71523469 "))
            assertEquals("psalazar", f.sentRecovery!!["usuario"]!!.jsonPrimitive.content)
            assertEquals("71523469", f.sentRecovery!!["documento"]!!.jsonPrimitive.content)
            assertNull(f.recoveryAuthorization, "la solicitud no usa sesión")
        }
    }

    @Test
    fun tooManyRecoveryRequestsShowTheServerReason() = runTest {
        val reason = "Hiciste varias solicitudes seguidas. Espera una hora o pide ayuda a Administración."
        Fixture(mustChange = false, recoveryStatus = 429, recoveryBody = """{"error":"$reason"}""").use { f ->
            val e = assertFailsWith<AccessRecoveryRejected> { f.remote.requestAccessRecovery(f.origin, "psalazar", "71523469") }
            assertEquals(reason, e.message)
        }
    }

    @Test
    fun wrongCurrentPasswordShowsTheServerReason() = runTest {
        Fixture(mustChange = true, changeStatus = 400, changeBody = """{"error":"La contraseña actual no coincide"}""").use { f ->
            f.remote.login(f.origin, "psalazar", "solo-test")
            val e = assertFailsWith<PasswordChangeRejected> { f.remote.changePassword("Otra-1234567", "Recepcion-2026!") }
            assertEquals("La contraseña actual no coincide", e.message)
        }
    }
}
