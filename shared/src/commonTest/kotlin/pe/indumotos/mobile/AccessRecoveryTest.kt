package pe.indumotos.mobile

import kotlin.test.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import kotlinx.serialization.json.JsonObject
import pe.indumotos.mobile.domain.*
import pe.indumotos.mobile.presentation.LogisticsViewModel

/** «Olvidé mi contraseña»: solicitud a Administración con usuario y documento, como la web. */
@OptIn(ExperimentalCoroutinesApi::class)
class AccessRecoveryTest {
    @BeforeTest
    fun setup() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun cleanup() {
        Dispatchers.resetMain()
    }

    private val sentMessage =
        "Si tu usuario y tu documento son correctos, tu solicitud llegó a Administración. " +
                "Cuando la aprueben, te entregarán una contraseña temporal en persona."

    @Test
    fun requiresUserAndDocumentBeforeSending() = runTest {
        val repo = Fake()
        val vm = LogisticsViewModel(repo, LogisticsUseCase(repo), repo)
        vm.requestRecovery("http://localhost", " ", "70123456")
        assertEquals("Escribe tu usuario.", vm.recovery.value.error)
        vm.requestRecovery("http://localhost", "psalazar", "")
        assertEquals("Escribe tu DNI o documento.", vm.recovery.value.error)
        advanceUntilIdle()
        assertTrue(repo.requests.isEmpty())
    }

    @Test
    fun sentRequestShowsTheServerMessageWithoutLoggingIn() = runTest {
        val repo = Fake(answer = sentMessage)
        val vm = LogisticsViewModel(repo, LogisticsUseCase(repo), repo)
        vm.requestRecovery("http://localhost", "psalazar", "71523469")
        advanceUntilIdle()
        assertEquals(listOf(Triple("http://localhost", "psalazar", "71523469")), repo.requests)
        assertEquals(sentMessage, vm.recovery.value.sent)
        assertNull(vm.state.value.access)
        assertNull(vm.state.value.error, "no mezcla el aviso con el del ingreso")
        vm.closeRecovery()
        assertNull(vm.recovery.value.sent)
    }

    @Test
    fun tooManyRequestsShowsTheServerReason() = runTest {
        val reason = "Hiciste varias solicitudes seguidas. Espera una hora o pide ayuda a Administración."
        val repo = Fake(rejection = reason)
        val vm = LogisticsViewModel(repo, LogisticsUseCase(repo), repo)
        vm.requestRecovery("http://localhost", "psalazar", "71523469")
        advanceUntilIdle()
        assertEquals(reason, vm.recovery.value.error)
        assertNull(vm.recovery.value.sent)
        assertFalse(vm.recovery.value.busy)
    }

    private class Fake(
        private val answer: String = "ok",
        private val rejection: String? = null
    ) : LogisticsRepository, LocationRepository {
        val requests = mutableListOf<Triple<String, String, String>>()

        override suspend fun requestAccessRecovery(baseUrl: String, user: String, document: String): String {
            rejection?.let { throw AccessRecoveryRejected(it) }
            requests += Triple(baseUrl, user, document)
            return answer
        }

        override suspend fun login(baseUrl: String, user: String, password: String): Access =
            error("No inicia sesión")

        override suspend fun inventory(filter: InventoryFilter, page: Int) = InventoryPage(emptyList(), 0, 0, 0)
        override suspend fun detail(module: Module, id: Long): JsonObject = error("No se consulta detalle")
        override suspend fun submit(path: String, body: JsonObject, method: String): JsonObject? = null
        override suspend fun logout() {}
        override fun clearSession() {}
        override suspend fun currentLocation(id: Long): LocationRecord? = null
        override suspend fun sites(): List<Site> = emptyList()
        override suspend fun registerLocation(id: Long, destinationId: Long): LocationRecord =
            error("No se registra ubicación")
    }
}
