package pe.indumotos.mobile

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import pe.indumotos.mobile.domain.*
import pe.indumotos.mobile.presentation.inventory.VehicleViewModel
import kotlin.test.*

/** Ficha ampliada: el móvil usa el mismo contrato que la API y la web. */
@OptIn(ExperimentalCoroutinesApi::class)
class VehicleCardViewModelTest {
    @BeforeTest
    fun setup() { Dispatchers.setMain(StandardTestDispatcher()) }

    @AfterTest
    fun cleanup() { Dispatchers.resetMain() }

    private class Fake : VehicleRepository {
        var card = VehicleCard()
        val saved = mutableListOf<VehicleSpecs>()
        var conflict = false
        var cardReads = 0

        override suspend fun journey(id: Long) = JsonObject(emptyMap())
        override suspend fun card(id: Long): VehicleCard { cardReads++; return card }
        override suspend fun save(id: Long, specs: VehicleSpecs): VehicleCard {
            saved += specs
            if (conflict) {
                card = card.copy(datos = card.datos.copy(anio = 2024, version = card.datos.version + 1), actualizadoPor = "Otra persona")
                throw AppException(AppError.Conflict("Otra persona cambió esta ficha."))
            }
            card = VehicleCard(specs.copy(version = specs.version + 1), actualizadoPor = "Rosa Huamán Torres")
            return card
        }
        override suspend fun photo(id: Long, photo: Long) = ByteArray(0)
        override suspend fun addPhoto(id: Long, photo: GuidePhoto) = card
        override suspend fun availability(id: Long) = error("no se usa")
        override suspend fun changeAvailability(id: Long, state: String, reason: String) = error("no se usa")
    }

    @Test
    fun leeLaRespuestaDeLaApiConQuienLaActualizo() {
        val json = Json { ignoreUnknownKeys = true }
        val card = json.decodeFromString<VehicleCard>("""{"datos":{"anio":2026,"cilindrada":150,"transmision":"Manual",
            "combustible":"Gasolina","descripcion":null,"version":2},"actualizadoPor":"Rosa Huamán Torres",
            "actualizadoEn":"2026-11-30T22:18:06.151736Z"}""")
        assertEquals(150, card.datos.cilindrada)
        assertEquals(2, card.datos.version)
        assertEquals("Rosa Huamán Torres", card.actualizadoPor)
        assertTrue(card.fotos.isEmpty())
    }

    @Test
    fun guardaConLaVersionLeidaYMuestraLaNueva() = runTest {
        val repo = Fake()
        val vm = VehicleViewModel(repo)
        vm.load(7, readState = false); advanceUntilIdle()
        vm.save(VehicleSpecs(2026, 150, "Manual", "Gasolina", null, vm.state.value.card!!.datos.version)); advanceUntilIdle()
        assertEquals(0, repo.saved.single().version)
        assertEquals(1, vm.state.value.card?.datos?.version)
        assertEquals("Características guardadas.", vm.state.value.message)
        assertNull(vm.state.value.error)
    }

    @Test
    fun siOtraPersonaGuardoAntesRecargaLaFichaYAvisa() = runTest {
        val repo = Fake()
        val vm = VehicleViewModel(repo)
        vm.load(7, readState = false); advanceUntilIdle()
        repo.conflict = true
        vm.save(VehicleSpecs(2026, null, null, null, null, 0)); advanceUntilIdle()
        assertEquals("Otra persona cambió esta ficha.", vm.state.value.error)
        assertEquals(2, repo.cardReads)
        assertEquals(1, vm.state.value.card?.datos?.version)
        assertEquals(2024, vm.state.value.card?.datos?.anio)
        assertFalse(vm.state.value.busy)
    }
}
