package pe.indumotos.mobile

import com.sun.net.httpserver.HttpServer
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.test.runTest
import java.net.InetSocketAddress
import java.util.Collections
import kotlin.test.*
import pe.indumotos.mobile.data.*
import pe.indumotos.mobile.domain.*

/**
 * Render (plan gratuito) duerme la API tras 15 minutos sin uso y tarda en despertar.
 * El ingreso espera a /api/health antes de iniciar sesión, y la app avisa que sigue en uso.
 */
class ServerWakeHttpTest {
    private class Fixture(private val healthDelayMs: Long) : AutoCloseable {
        val calls: MutableList<String> = Collections.synchronizedList(mutableListOf())
        val client = createHttpClient(OkHttp.create())
        val remote = RemoteRepository(client)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val origin = "http://127.0.0.1:${server.address.port}"

        init {
            server.createContext("/api") { e ->
                val path = e.requestURI.path.removePrefix("/api/")
                calls += path
                if (path == "health") Thread.sleep(healthDelayMs)
                val body = when (path) {
                    "health" -> """{"estado":"ok"}"""
                    "v1/auth/login" -> """{"accessToken":"token-ficticio-solo-test","expiresIn":900}"""
                    "v1/auth/me" -> """{"usuarioId":7,"nombreUsuario":"rhuaman","rolCodigo":"INVENTARIOS","permisos":[]}"""
                    else -> "{}"
                }.toByteArray()
                e.responseHeaders.add("Content-Type", "application/json")
                e.sendResponseHeaders(200, body.size.toLong())
                e.responseBody.use { it.write(body) }
            }
            server.executor = java.util.concurrent.Executors.newCachedThreadPool()
            server.start()
        }

        override fun close() {
            server.stop(0)
            client.close()
        }
    }

    @Test
    fun alIngresarEsperaQueElServidorDespierteAntesDeIniciarSesion() = runTest {
        // 25 s: más que la espera normal de una consulta (20 s), como un servidor que está despertando.
        Fixture(healthDelayMs = 25_000).use { f ->
            val access = f.remote.login(f.origin, "rhuaman", "clave-de-prueba")
            assertEquals("rhuaman", access.nombreUsuario)
            assertEquals(listOf("health", "v1/auth/login", "v1/auth/me"), f.calls.take(3))
        }
    }

    @Test
    fun conLaSesionAbiertaAvisaQueLaAppSigueEnUso() = runTest {
        Fixture(healthDelayMs = 0).use { f ->
            f.remote.login(f.origin, "rhuaman", "clave-de-prueba")
            f.calls.clear()
            f.remote.keepAlive()
            assertEquals(listOf("health"), f.calls)
        }
    }

    @Test
    fun sinServidorElIngresoInformaQueNoHayConexion() = runTest {
        val f = Fixture(healthDelayMs = 0)
        val origin = f.origin
        f.close()
        val error = assertFailsWith<AppException> { RemoteRepository(createHttpClient(OkHttp.create())).login(origin, "rhuaman", "x") }
        assertEquals(AppError.Network, error.error)
    }
}
