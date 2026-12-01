package pe.indumotos.mobile

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import pe.indumotos.mobile.domain.*
import pe.indumotos.mobile.presentation.LogisticsViewModel
import kotlin.test.*

/** Inventario muestra lo mismo que la web: página 1 con las motos más recientes primero. */
@OptIn(ExperimentalCoroutinesApi::class)
class InventoryOrderTest {
    @BeforeTest
    fun setup() { Dispatchers.setMain(StandardTestDispatcher()) }

    @AfterTest
    fun cleanup() { Dispatchers.resetMain() }

    /** Igual que la API: 48 motos, 20 por página, de la más reciente (#48) a la más antigua (#1). */
    private class Api : LogisticsRepository, LocationRepository {
        val pagesAsked = mutableListOf<Int>()
        override suspend fun login(baseUrl: String, user: String, password: String) =
            Access(1, user, "INVENTARIOS", listOf(Permission("INVENTARIO_CONSULTAR", true)))
        override suspend fun inventory(filter: InventoryFilter, page: Int): InventoryPage {
            pagesAsked += page
            val ids = (48L downTo 1L).toList()
            return InventoryPage(ids.drop(page * 20).take(20).map { JsonObject(mapOf("id" to JsonPrimitive(it))) },
                page, 3, ids.size.toLong())
        }
        override suspend fun detail(module: Module, id: Long): JsonObject = error("no se usa")
        override suspend fun submit(path: String, body: JsonObject, method: String): JsonObject? = null
        override suspend fun logout() {}
        override fun clearSession() {}
        override suspend fun currentLocation(id: Long): LocationRecord? = null
        override suspend fun sites() = emptyList<Site>()
        override suspend fun registerLocation(id: Long, destinationId: Long): LocationRecord = error("no se usa")
    }

    private fun ids(vm: LogisticsViewModel) = vm.state.value.rows.map { it["id"]!!.jsonPrimitive.long }

    @Test
    fun alAbrirMuestraLaPaginaUnoConLoMasRecientePrimero() = runTest {
        val api = Api()
        val vm = LogisticsViewModel(api, LogisticsUseCase(api), api)
        vm.login("http://localhost", "rhuaman", "x"); advanceUntilIdle()
        vm.open(Module.INVENTORY); advanceUntilIdle()
        assertEquals(listOf(0), api.pagesAsked)
        assertEquals(0, vm.state.value.page)
        assertEquals(3, vm.state.value.pages)
        assertEquals(48L, ids(vm).first())
        assertEquals(20, ids(vm).size)
    }

    @Test
    fun alPasarDePaginaSigueElMismoOrden() = runTest {
        val api = Api()
        val vm = LogisticsViewModel(api, LogisticsUseCase(api), api)
        vm.login("http://localhost", "rhuaman", "x"); advanceUntilIdle()
        vm.open(Module.INVENTORY); advanceUntilIdle()
        vm.page(2); advanceUntilIdle()
        assertEquals((8L downTo 1L).toList(), ids(vm))
        vm.page(1); advanceUntilIdle()
        assertEquals(28L, ids(vm).first())
    }
}
