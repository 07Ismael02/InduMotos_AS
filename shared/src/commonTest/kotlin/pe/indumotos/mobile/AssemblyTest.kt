package pe.indumotos.mobile

import kotlin.test.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import kotlinx.serialization.json.JsonObject
import pe.indumotos.mobile.domain.*
import pe.indumotos.mobile.presentation.LogisticsViewModel
import pe.indumotos.mobile.presentation.assembly.AssemblyViewModel

/** Pedidos de ensamblaje del mecánico (mismas reglas que FlujoPedidoArmado del backend y la web). */
@OptIn(ExperimentalCoroutinesApi::class)
class AssemblyTest {
    @BeforeTest
    fun setup() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun cleanup() {
        Dispatchers.resetMain()
    }

    private fun order(id: Long, estado: String, fecha: String = "2026-11-30T15:00:00Z") = AssemblyOrder(
        id = id, motocicletaId = 10 + id, marca = "Honda", modelo = "CB 190R", color = "Rojo",
        chasis = "LXDM26B000000000$id", mecanico = "JORGE FLORES DÍAZ", estado = estado,
        observacion = "Revisar espejos", solicitante = "lcastro", fecha = fecha,
        actualizadoEn = "2026-11-30T15:00:00.123456Z"
    )

    @Test
    fun flowRulesMatchTheServer() {
        assertEquals("En espera", AssemblyFlow.label("PENDIENTE"))
        assertEquals("En espera", AssemblyFlow.label("EN_ESPERA"))
        assertEquals("Armando", AssemblyFlow.label("EN_PROCESO"))
        assertEquals("Armada", AssemblyFlow.label("TERMINADO"))
        assertEquals("PENDIENTE", AssemblyFlow.initialChoice("EN_ESPERA"))
        assertNull(AssemblyFlow.problem("PENDIENTE", "EN_PROCESO", "", false))
        assertNotNull(AssemblyFlow.problem("EN_PROCESO", "PENDIENTE", " ", false), "en espera pide motivo")
        assertNull(AssemblyFlow.problem("EN_PROCESO", "PENDIENTE", "Falta una pieza", false))
        assertNotNull(AssemblyFlow.problem("EN_PROCESO", "TERMINADO", "", false), "terminar pide confirmar")
        assertNull(AssemblyFlow.problem("EN_PROCESO", "TERMINADO", "", true))
        assertNotNull(AssemblyFlow.problem("TERMINADO", "EN_PROCESO", "", false), "corregir pide motivo")
        assertNotNull(AssemblyFlow.problem("CANCELADO", "EN_PROCESO", "x", false))
        assertNotNull(AssemblyFlow.problem("EN_PROCESO", "EN_PROCESO", "", false))
    }

    @Test
    fun activeOrdersAreListedFirst() = runTest {
        val repo = Fake(listOf(order(1, "TERMINADO", "2026-11-30T16:00:00Z"), order(2, "PENDIENTE"), order(3, "EN_PROCESO")))
        val vm = AssemblyViewModel(repo)
        vm.list()
        advanceUntilIdle()
        assertEquals(listOf(2L, 3L, 1L).toSet(), vm.state.value.orders.map { it.id }.toSet())
        assertEquals(1L, vm.state.value.orders.last().id)
    }

    @Test
    fun eachOrderShowsTheSameColumnsAsTheWeb() {
        val unseen = order(1, "PENDIENTE")
        val lines = AssemblyText.details(unseen)
        assertEquals("Mecánico: JORGE FLORES DÍAZ", lines[0])
        assertEquals("Sin ver", lines[1])
        assertTrue(lines[2].startsWith("Estado guardado · "))
        assertEquals("Indicaciones: Revisar espejos", lines[3])

        val seen = unseen.copy(vistoEn = "2026-11-30T16:00:00Z", observacion = null, reposicionId = 7)
        assertTrue(AssemblyText.reading(seen)!!.startsWith("Visto · "))
        assertEquals("Indicaciones: Sin observación · Reposición #7", AssemblyText.details(seen).last())
    }

    @Test
    fun theListRefreshesWithOrdersCreatedOnTheWebButNotWhileAnOrderIsOpen() = runTest {
        val repo = Fake(listOf(order(1, "PENDIENTE")))
        val vm = AssemblyViewModel(repo)
        vm.list()
        advanceUntilIdle()
        // En la web, Facturación asigna otro pedido al mecánico.
        repo.orders[2] = order(2, "PENDIENTE", "2026-11-30T17:00:00Z")
        vm.refresh()
        advanceUntilIdle()
        assertEquals(setOf(1L, 2L), vm.state.value.orders.map { it.id }.toSet())
        assertNull(vm.state.value.error)

        // Con un pedido abierto, la actualización automática no interrumpe al mecánico.
        vm.select(1)
        advanceUntilIdle()
        repo.orders[3] = order(3, "PENDIENTE")
        vm.refresh()
        advanceUntilIdle()
        assertEquals(1L, vm.state.value.selected?.id)
        assertEquals(setOf(1L, 2L), vm.state.value.orders.map { it.id }.toSet())
    }

    @Test
    fun openingAnOrderMarksItSeenAndLoadsItsHistory() = runTest {
        val repo = Fake(listOf(order(2, "PENDIENTE")))
        val vm = AssemblyViewModel(repo)
        vm.select(2)
        advanceUntilIdle()
        assertEquals(listOf(2L), repo.opened)
        assertEquals(2L, vm.state.value.selected?.id)
        assertEquals(1, vm.state.value.events.size)
    }

    @Test
    fun invalidChangeIsNotSent() = runTest {
        val repo = Fake(listOf(order(3, "EN_PROCESO")))
        val vm = AssemblyViewModel(repo)
        vm.select(3)
        advanceUntilIdle()
        vm.advance("TERMINADO", "", confirmed = false)
        advanceUntilIdle()
        assertEquals("Marca la confirmación solo si esta moto está completamente armada.", vm.state.value.error)
        assertTrue(repo.changes.isEmpty())
    }

    @Test
    fun changeSendsWhatTheMechanicSawAndShowsTheNewState() = runTest {
        val repo = Fake(listOf(order(3, "EN_PROCESO")))
        val vm = AssemblyViewModel(repo)
        vm.select(3)
        advanceUntilIdle()
        vm.advance("TERMINADO", "  ", confirmed = true)
        advanceUntilIdle()
        val (id, change) = repo.changes.single()
        assertEquals(3L, id)
        assertEquals(AssemblyChange("TERMINADO", "EN_PROCESO", "2026-11-30T15:00:00.123456Z", true, ""), change)
        assertEquals("TERMINADO", vm.state.value.selected?.estado)
        assertEquals("Pedido #3: Armada guardado.", vm.state.value.message)
    }

    @Test
    fun conflictShowsTheServerReasonAndTheCurrentState() = runTest {
        val repo = Fake(listOf(order(3, "EN_PROCESO")), conflict = "Otra persona cambió este pedido. Revisa su estado actual.")
        val vm = AssemblyViewModel(repo)
        vm.select(3)
        advanceUntilIdle()
        repo.serverState = "PENDIENTE"
        vm.advance("TERMINADO", "", confirmed = true)
        advanceUntilIdle()
        assertEquals("Otra persona cambió este pedido. Revisa su estado actual.", vm.state.value.error)
        assertEquals("PENDIENTE", vm.state.value.selected?.estado, "muestra el estado vigente")
        assertNull(vm.state.value.message)
    }

    @Test
    fun onlyAssemblyRoleWithPermissionSeesTheModule() = runTest {
        val mechanic = NavFake("ENSAMBLAJE", listOf(Permission(PREPARE_UNITS, true)))
        val vm = LogisticsViewModel(mechanic, LogisticsUseCase(mechanic), mechanic)
        vm.login("http://localhost", "jflores", "unused")
        advanceUntilIdle()
        assertEquals(listOf(Module.ASSEMBLY), Module.entries.filter(vm::canRead))

        // Almacén también tiene PREPARACION_ACTUALIZAR en el equipo, pero no arma motos: no ve el módulo.
        val warehouse = NavFake("ALMACEN", listOf(Permission(PREPARE_UNITS, true)))
        val other = LogisticsViewModel(warehouse, LogisticsUseCase(warehouse), warehouse)
        other.login("http://localhost", "psalazar", "unused")
        advanceUntilIdle()
        assertFalse(other.canRead(Module.ASSEMBLY))

        val noPermission = NavFake("ENSAMBLAJE", emptyList())
        val third = LogisticsViewModel(noPermission, LogisticsUseCase(noPermission), noPermission)
        third.login("http://localhost", "lparedes", "unused")
        advanceUntilIdle()
        assertFalse(third.canRead(Module.ASSEMBLY))
    }

    private inner class Fake(initial: List<AssemblyOrder>, private val conflict: String? = null) : AssemblyRepository {
        val orders = initial.associateBy { it.id }.toMutableMap()
        val opened = mutableListOf<Long>()
        val changes = mutableListOf<Pair<Long, AssemblyChange>>()
        var serverState: String? = null

        override suspend fun orders() = orders.values.toList()
        override suspend fun open(id: Long): AssemblyOrder {
            opened += id
            val current = orders.getValue(id)
            return serverState?.let { current.copy(estado = it) } ?: current
        }

        override suspend fun history(id: Long) = listOf(AssemblyEvent("PENDIENTE", "lcastro", null, "2026-11-30T15:00:00Z"))
        override suspend fun advance(id: Long, change: AssemblyChange) {
            conflict?.let { throw AppException(AppError.Conflict(it)) }
            changes += id to change
            orders[id] = orders.getValue(id).copy(estado = change.estado)
        }
    }

    private class NavFake(private val role: String, private val permissions: List<Permission>) :
        LogisticsRepository, LocationRepository {
        override suspend fun login(baseUrl: String, user: String, password: String) = Access(1, user, role, permissions)
        override suspend fun inventory(filter: InventoryFilter, page: Int) = InventoryPage(emptyList(), 0, 0, 0)
        override suspend fun detail(module: Module, id: Long): JsonObject = error("No se consulta detalle")
        override suspend fun submit(path: String, body: JsonObject, method: String): JsonObject? = null
        override suspend fun logout() {}
        override fun clearSession() {}
        override suspend fun currentLocation(id: Long): LocationRecord? = null
        override suspend fun sites(): List<Site> = emptyList()
        override suspend fun registerLocation(id: Long, destinationId: Long): LocationRecord = error("No se registra")
    }
}
