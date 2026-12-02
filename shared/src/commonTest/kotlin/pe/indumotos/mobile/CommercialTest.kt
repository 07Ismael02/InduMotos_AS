package pe.indumotos.mobile

import kotlin.test.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import pe.indumotos.mobile.domain.*
import pe.indumotos.mobile.presentation.commercial.SearchViewModel

/** Rol Comercial: Buscar motos y Salida y recepción con las mismas reglas y textos que la web. */
@OptIn(ExperimentalCoroutinesApi::class)
class CommercialTest {
    @BeforeTest
    fun setup() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest
    fun cleanup() = Dispatchers.resetMain()

    private fun bike(id: Long, disponibilidad: String = "DISPONIBLE", preparacion: String = "EN_CAJA", motivo: String = "Sin bloqueo registrado") =
        CommercialBike(id, "Ronco", "Carguera 200", "Rojo", "LXDM26D00000000$id", "MT1", "118-2026", "11",
            "Despacho Ate", preparacion, disponibilidad, motivo, null)

    @Test
    fun theStateTextsAreTheSameAsTheWeb() {
        assertEquals("En almacén", CommercialText.state(bike(1)))
        assertEquals("Armando", CommercialText.state(bike(1, preparacion = "EN_ENSAMBLAJE")))
        assertEquals("Disponible", CommercialText.state(bike(1, preparacion = "ARMADA")))
        assertEquals("Vendida", CommercialText.state(bike(1, disponibilidad = "VENDIDA")))
        assertEquals("Comprometida", CommercialText.state(bike(1, disponibilidad = "ASIGNADA")))
        assertEquals("En caja", CommercialText.condition(bike(1)))
        assertEquals("Por confirmar", CommercialText.condition(bike(1, preparacion = "SIN_CONFIRMAR")))
        assertEquals("En caja y disponible para venta. Necesita ensamblaje antes de entregarla armada.", CommercialText.summary(bike(1)))
        assertNull(CommercialText.blockReason(bike(1)))
        assertEquals("Reservada para otra tienda", CommercialText.blockReason(bike(1, "BLOQUEADA", motivo = "Reservada para otra tienda")))
        assertEquals("Sin ubicación confirmada", CommercialText.location(bike(1).copy(ubicacion = null)))
    }

    @Test
    fun theFiltersAreChainedLikeTheWeb() {
        val o = listOf(
            CommercialOption("Bajaj", "Boxer 150", "Negro"), CommercialOption("Bajaj", "Boxer 150", "Rojo"),
            CommercialOption("Ronco", "Carguera 200", "Azul")
        )
        assertEquals(listOf("Bajaj", "Ronco"), CommercialText.brands(o))
        assertEquals(listOf("Boxer 150"), CommercialText.models(o, "Bajaj"))
        assertEquals(listOf("Negro", "Rojo"), CommercialText.colors(o, "Bajaj", "Boxer 150"))
    }

    @Test
    fun searchOpensWithTheWholeInventoryAndPagesOfTen() = runTest {
        val calls = mutableListOf<Pair<CommercialFilter, Int>>()
        val repo = object : CommercialRepository {
            override suspend fun search(filter: CommercialFilter, page: Int): CommercialPage {
                calls += filter to page
                return CommercialPage(listOf(bike(1)), page, 23)
            }
            override suspend fun options() = listOf(CommercialOption("Ronco", "Carguera 200", "Rojo"))
            override suspend fun places() = listOf(CommercialPlace(6, "Despacho Ate"))
        }
        val vm = SearchViewModel(repo)
        vm.start()
        advanceUntilIdle()
        assertEquals(CommercialFilter() to 0, calls.single())
        assertEquals(3, vm.pages())
        vm.search(CommercialFilter(chasis = "0023", ubicacionId = 6), 1)
        advanceUntilIdle()
        assertEquals(CommercialFilter(chasis = "0023", ubicacionId = 6) to 1, calls.last())
        assertEquals(1, vm.state.value.result?.pagina)
    }

    @Test
    fun dispatchAndReceptionFollowTheWebRules() {
        val inTransit = Shipment(23, "LXDM26D0000000023", "Despacho Ate", "Tienda Ate", "EN_TRANSITO", "2026-12-01T10:00:00Z")
        val received = inTransit.copy(estado = "RECIBIDA", recibidoEn = "2026-12-01T12:00:00Z")
        // La sección aparece con la reposición atendida o con envíos.
        assertTrue(ShipmentRules.shows("ATENDIDA", emptyList()))
        assertFalse(ShipmentRules.shows("EN_PREPARACION", emptyList()))
        // Almacén registra la salida una sola vez.
        assertTrue(ShipmentRules.canDispatch(true, "ATENDIDA", emptyList()))
        assertFalse(ShipmentRules.canDispatch(true, "ATENDIDA", listOf(inTransit)))
        assertFalse(ShipmentRules.canDispatch(false, "ATENDIDA", emptyList()))
        // Solo quien pidió la reposición confirma que llegó (sin importar mayúsculas), o Administración.
        assertTrue(ShipmentRules.canReceive(true, inTransit, "dvargas", "DVargas", "COMERCIAL"))
        assertFalse(ShipmentRules.canReceive(true, inTransit, "dvargas", "ksoto", "COMERCIAL"))
        assertTrue(ShipmentRules.canReceive(true, inTransit, "dvargas", "admin", "ADMIN"))
        assertFalse(ShipmentRules.canReceive(true, received, "dvargas", "dvargas", "COMERCIAL"))
        assertFalse(ShipmentRules.canReceive(false, inTransit, "dvargas", "dvargas", "COMERCIAL"))
        assertEquals("En camino", ShipmentRules.label("EN_TRANSITO"))
        assertEquals("Recibida en tienda", ShipmentRules.label("RECIBIDA"))
    }

    @Test
    fun comercialSeesSearchAndRequestsButOtherRolesDoNot() {
        assertTrue(FieldAccess.belongsToRole("COMERCIAL", Module.SEARCH))
        assertTrue(FieldAccess.belongsToRole("COMERCIAL", Module.REQUESTS))
        assertTrue(FieldAccess.belongsToRole("FACTURACION", Module.SEARCH))
        listOf("ALMACEN", "ENSAMBLAJE", "INVENTARIOS").forEach {
            assertFalse(FieldAccess.belongsToRole(it, Module.SEARCH), it)
        }
    }
}
