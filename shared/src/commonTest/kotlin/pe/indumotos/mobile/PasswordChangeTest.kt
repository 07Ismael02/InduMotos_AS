package pe.indumotos.mobile

import kotlin.test.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import kotlinx.serialization.json.JsonObject
import pe.indumotos.mobile.domain.*
import pe.indumotos.mobile.presentation.LogisticsViewModel

/** Cambio obligatorio de la contraseña temporal que entrega Administración (mismo flujo que la web). */
@OptIn(ExperimentalCoroutinesApi::class)
class PasswordChangeTest {
    @BeforeTest
    fun setup() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun cleanup() {
        Dispatchers.resetMain()
    }

    @Test
    fun policyMatchesTheServerRule() {
        assertTrue(PasswordPolicy.meets("Recepcion-2026!"))
        assertFalse(PasswordPolicy.meets("Corta-1!"), "menos de 12 caracteres")
        assertFalse(PasswordPolicy.meets("sinmayuscula-2026"), "sin mayúscula")
        assertFalse(PasswordPolicy.meets("SINMINUSCULA-2026"), "sin minúscula")
        assertFalse(PasswordPolicy.meets("SinNumero-Clave!"), "sin número")
        assertFalse(PasswordPolicy.meets("SinSimbolo2026Ab"), "sin símbolo")
        assertFalse(PasswordPolicy.meets("Con Espacio-2026"), "con espacio")
        assertTrue(PasswordPolicy.containsPersonalData("Psalazar#2026x", "psalazar"))
        assertTrue(PasswordPolicy.containsPersonalData("Castañeda-2026!", "Lucía Castaneda"), "sin distinguir tildes")
        assertFalse(PasswordPolicy.containsPersonalData("Recepcion-2026!", "ana", "psalazar"))
    }

    @Test
    fun formProblemsAreReportedBeforeCallingTheServer() {
        val user = "psalazar"
        assertNotNull(PasswordPolicy.problem("", "Recepcion-2026!", "Recepcion-2026!", user))
        assertEquals(PasswordPolicy.MESSAGE, PasswordPolicy.problem("Temporal-1234", "corta", "corta", user))
        assertEquals(PasswordPolicy.PERSONAL, PasswordPolicy.problem("Temporal-1234", "Psalazar#2026x", "Psalazar#2026x", user))
        assertNotNull(PasswordPolicy.problem("Recepcion-2026!", "Recepcion-2026!", "Recepcion-2026!", user))
        assertNotNull(PasswordPolicy.problem("Temporal-1234", "Recepcion-2026!", "Recepcion-2026?", user))
        assertNull(PasswordPolicy.problem("Temporal-1234", "Recepcion-2026!", "Recepcion-2026!", user))
    }

    @Test
    fun temporaryPasswordShowsOnlyTheChangeScreen() = runTest {
        val repo = Fake(pending = true)
        val vm = LogisticsViewModel(repo, LogisticsUseCase(repo), repo)
        vm.login("http://localhost", "psalazar", "temporal")
        advanceUntilIdle()
        assertTrue(vm.state.value.passwordChange)
        assertNotNull(vm.state.value.access)
    }

    @Test
    fun normalLoginDoesNotAskForAChange() = runTest {
        val repo = Fake(pending = false)
        val vm = LogisticsViewModel(repo, LogisticsUseCase(repo), repo)
        vm.login("http://localhost", "psalazar", "habitual")
        advanceUntilIdle()
        assertFalse(vm.state.value.passwordChange)
    }

    @Test
    fun invalidNewPasswordIsNotSent() = runTest {
        val repo = Fake(pending = true)
        val vm = LogisticsViewModel(repo, LogisticsUseCase(repo), repo)
        vm.login("http://localhost", "psalazar", "temporal")
        advanceUntilIdle()
        vm.changePassword("Temporal-1234", "corta", "corta")
        advanceUntilIdle()
        assertEquals(PasswordPolicy.MESSAGE, vm.state.value.error)
        assertEquals(0, repo.changes.size)
        assertTrue(vm.state.value.passwordChange)
    }

    @Test
    fun acceptedChangeReturnsToLoginLikeTheWeb() = runTest {
        val repo = Fake(pending = true)
        val vm = LogisticsViewModel(repo, LogisticsUseCase(repo), repo)
        vm.login("http://localhost", "psalazar", "temporal")
        advanceUntilIdle()
        vm.changePassword("Temporal-1234", "Recepcion-2026!", "Recepcion-2026!")
        advanceUntilIdle()
        assertEquals(listOf("Temporal-1234" to "Recepcion-2026!"), repo.changes)
        assertNull(vm.state.value.access)
        assertFalse(vm.state.value.passwordChange)
        assertEquals("Contraseña actualizada. Ingresa con tu contraseña nueva.", vm.state.value.message)
        assertEquals(1, repo.clearCalls)
        // La pantalla de ingreso busca cuentas sin conexión al abrirse; el aviso debe seguir visible.
        vm.findOffline("http://localhost")
        advanceUntilIdle()
        assertEquals("Contraseña actualizada. Ingresa con tu contraseña nueva.", vm.state.value.message)
    }

    @Test
    fun serverReasonIsShownAndTheScreenStays() = runTest {
        val reason = "Tu contraseña temporal venció. Pide a Administración que te asigne una nueva."
        val repo = Fake(pending = true, rejection = reason)
        val vm = LogisticsViewModel(repo, LogisticsUseCase(repo), repo)
        vm.login("http://localhost", "psalazar", "temporal")
        advanceUntilIdle()
        vm.changePassword("Temporal-1234", "Recepcion-2026!", "Recepcion-2026!")
        advanceUntilIdle()
        assertEquals(reason, vm.state.value.error)
        assertTrue(vm.state.value.passwordChange)
        assertNotNull(vm.state.value.access)
    }

    private class Fake(
        private val pending: Boolean,
        private val rejection: String? = null
    ) : LogisticsRepository, LocationRepository {
        val changes = mutableListOf<Pair<String, String>>()
        var clearCalls = 0
        private var waiting = false

        override suspend fun login(baseUrl: String, user: String, password: String): Access {
            waiting = pending
            return Access(1, user, "ALMACEN", listOf(Permission("INVENTARIO_CONSULTAR", true)))
        }

        override fun passwordChangePending() = waiting

        override suspend fun changePassword(current: String, new: String) {
            rejection?.let { throw PasswordChangeRejected(it) }
            changes += current to new
            waiting = false
        }

        override suspend fun inventory(filter: InventoryFilter, page: Int) = InventoryPage(emptyList(), 0, 0, 0)
        override suspend fun detail(module: Module, id: Long): JsonObject = error("No se consulta detalle")
        override suspend fun submit(path: String, body: JsonObject, method: String): JsonObject? = null
        override suspend fun logout() {}
        override fun clearSession() {
            clearCalls++
            waiting = false
        }

        override suspend fun currentLocation(id: Long): LocationRecord? = null
        override suspend fun sites(): List<Site> = emptyList()
        override suspend fun registerLocation(id: Long, destinationId: Long): LocationRecord =
            error("No se registra ubicación")
    }
}
