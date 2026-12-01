package pe.indumotos.mobile

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import pe.indumotos.mobile.domain.*
import pe.indumotos.mobile.presentation.inventory.VehicleArea
import pe.indumotos.mobile.presentation.inventory.VehicleViewModel
import kotlin.test.*

/** Ficha ampliada: el móvil usa el mismo contrato y las mismas reglas que la API y la web. */
@OptIn(ExperimentalCoroutinesApi::class)
class VehicleCardViewModelTest {
    @BeforeTest
    fun setup() { Dispatchers.setMain(StandardTestDispatcher()) }

    @AfterTest
    fun cleanup() { Dispatchers.resetMain() }

    private val cb190 = CatalogReference("COMBUSTION", 184, "Mecánica de 5 velocidades", "Manual")
    private val eUrban = CatalogReference("ELECTRICA", null, "Automática", "Automática")

    private class Fake : VehicleRepository {
        var card = VehicleCard()
        val saved = mutableListOf<VehicleSpecs>()
        var conflict = false
        var cardReads = 0
        var availabilityFails = false

        override suspend fun journey(id: Long) = JsonObject(emptyMap())
        override suspend fun card(id: Long): VehicleCard { cardReads++; return card }
        override suspend fun save(id: Long, specs: VehicleSpecs): VehicleCard {
            saved += specs
            if (conflict) {
                card = card.copy(datos = card.datos.copy(anio = 2024, version = card.datos.version + 1), actualizadoPor = "Otra persona")
                throw AppException(AppError.Conflict("Otra persona cambió esta ficha."))
            }
            card = card.copy(datos = specs.copy(version = specs.version + 1), actualizadoPor = "Rosa Huamán Torres")
            return card
        }
        override suspend fun history(id: Long) =
            listOf(VehicleChange(card.datos, "Rosa Huamán Torres", "2026-11-30T22:18:06Z"))
        val removed = mutableListOf<Long>()
        var uploads = 0
        override suspend fun photo(id: Long, photo: Long) = byteArrayOf(photo.toByte())
        override suspend fun addPhoto(id: Long, photo: GuidePhoto): VehicleCard {
            uploads++
            card = card.copy(fotos = card.fotos + VehiclePhoto(card.fotos.size + 10L, photo.mime, "2026-11-30T22:00:00Z", "Rosa Huamán Torres"))
            return card
        }
        override suspend fun removePhoto(id: Long, photo: Long): VehicleCard {
            removed += photo
            card = card.copy(fotos = card.fotos.filterNot { it.id == photo })
            return card
        }
        override suspend fun availability(id: Long): VehicleAvailability {
            if (availabilityFails) throw AppException(AppError.Forbidden)
            return VehicleAvailability(id, "CH", "Honda", "CB 190R", "Rojo", null, "DISPONIBLE", "Lista", puedeOfrecerse = true)
        }
        override suspend fun changeAvailability(id: Long, state: String, reason: String) = availability(id)
    }

    @Test
    fun leeLaRespuestaDeLaApiConElCatalogoYQuienLaActualizo() {
        val json = Json { ignoreUnknownKeys = true }
        val card = json.decodeFromString<VehicleCard>("""{"datos":{"anio":2026,"cilindrada":184,"transmision":"Manual",
            "combustible":"Gasolina","descripcion":null,"version":2},"catalogo":{"motorizacion":"COMBUSTION","cilindrada":184,
            "transmision":"Mecánica de 5 velocidades","transmisionTipo":"Manual"},"actualizadoPor":"Rosa Huamán Torres",
            "actualizadoEn":"2026-11-30T22:18:06.151736Z","aviso":null}""")
        assertEquals(184, card.catalogo.cilindrada)
        assertTrue(card.catalogo.combustion)
        assertEquals(2, card.datos.version)
        assertEquals("Rosa Huamán Torres", card.actualizadoPor)
        assertTrue(card.fotos.isEmpty())
    }

    @Test
    fun guardaConLaVersionLeidaYMuestraElMensajeEnCaracteristicas() = runTest {
        val repo = Fake()
        val vm = VehicleViewModel(repo)
        vm.load(7, readState = false); advanceUntilIdle()
        vm.save(VehicleSpecs(2026, 150, "Manual", "Gasolina", null, vm.state.value.card!!.datos.version)); advanceUntilIdle()
        assertEquals(0, repo.saved.single().version)
        assertEquals(1, vm.state.value.card?.datos?.version)
        assertEquals("Características guardadas.", vm.state.value.messages[VehicleArea.SPECS])
        assertTrue(vm.state.value.errors.isEmpty())
    }

    @Test
    fun siOtraPersonaGuardoAntesRecargaLaFichaYAvisaEnCaracteristicas() = runTest {
        val repo = Fake()
        val vm = VehicleViewModel(repo)
        vm.load(7, readState = false); advanceUntilIdle()
        repo.conflict = true
        vm.save(VehicleSpecs(2026, null, null, null, null, 0)); advanceUntilIdle()
        assertEquals("Otra persona cambió esta ficha.", vm.state.value.errors[VehicleArea.SPECS])
        assertEquals(2, repo.cardReads)
        assertEquals(1, vm.state.value.card?.datos?.version)
        assertEquals(2024, vm.state.value.card?.datos?.anio)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun siFallaLaDisponibilidadLasCaracteristicasSeSiguenMostrando() = runTest {
        val repo = Fake().apply { availabilityFails = true }
        val vm = VehicleViewModel(repo)
        vm.load(7, readState = true); advanceUntilIdle()
        assertNotNull(vm.state.value.card)
        assertNull(vm.state.value.availability)
        assertNotNull(vm.state.value.errors[VehicleArea.STATUS])
        assertNull(vm.state.value.errors[VehicleArea.SPECS])
    }

    @Test
    fun cargaElHistorial() = runTest {
        val repo = Fake()
        val vm = VehicleViewModel(repo)
        vm.load(7, readState = false); advanceUntilIdle()
        vm.history(); advanceUntilIdle()
        assertEquals("Rosa Huamán Torres", vm.state.value.history?.single()?.actor)
    }

    private fun photos(n: Int) = (1..n).map { VehiclePhoto(it.toLong(), "image/jpeg", "2026-11-30T22:00:00Z", "Rosa Huamán Torres") }
    private val jpeg = GuidePhoto("moto.jpg", "image/jpeg", byteArrayOf(1, 2, 3))

    @Test
    fun adjuntarMuestraLaFotoNuevaConSuMensaje() = runTest {
        val repo = Fake().apply { card = VehicleCard(fotos = photos(1)) }
        val vm = VehicleViewModel(repo)
        vm.load(7, readState = false); advanceUntilIdle()
        vm.upload(jpeg); advanceUntilIdle()
        assertEquals(2, vm.state.value.card?.fotos?.size)
        assertEquals(1, vm.state.value.index)
        assertEquals("Fotografía adjunta.", vm.state.value.messages[VehicleArea.PHOTOS])
    }

    @Test
    fun conTresFotosNoSeAdjuntaOtraYSeExplicaEnFotografias() = runTest {
        val repo = Fake().apply { card = VehicleCard(fotos = photos(VehiclePhotoRules.MAX_PHOTOS)) }
        val vm = VehicleViewModel(repo)
        vm.load(7, readState = false); advanceUntilIdle()
        vm.upload(jpeg); advanceUntilIdle()
        assertEquals(0, repo.uploads)
        assertTrue(vm.state.value.errors[VehicleArea.PHOTOS]!!.contains("3 fotos"))
    }

    @Test
    fun quitarLaUltimaFotoMuestraLaAnteriorYQuitarTodasDejaLaSeccionVacia() = runTest {
        val repo = Fake().apply { card = VehicleCard(fotos = photos(2)) }
        val vm = VehicleViewModel(repo)
        vm.load(7, readState = false); advanceUntilIdle()
        vm.photo(1); advanceUntilIdle()
        vm.removePhoto(2); advanceUntilIdle()
        assertEquals(listOf(2L), repo.removed)
        assertEquals(0, vm.state.value.index)
        assertEquals(1, vm.state.value.image?.single()?.toInt())
        assertEquals("Foto quitada.", vm.state.value.messages[VehicleArea.PHOTOS])
        vm.removePhoto(1); advanceUntilIdle()
        assertTrue(vm.state.value.card!!.fotos.isEmpty())
        assertNull(vm.state.value.image)
    }

    @Test
    fun leeElAutorDeCadaFoto() {
        val card = Json { ignoreUnknownKeys = true }.decodeFromString<VehicleCard>("""{"datos":{"version":0},
            "fotos":[{"id":1,"mime":"image/png","tamano":1204612,"fecha":"2026-12-01T00:12:14Z","autor":"Rosa Huamán Torres"}]}""")
        assertEquals("Rosa Huamán Torres", card.fotos.single().autor)
    }

    @Test
    fun lasOpcionesRespetanLaFichaTecnicaDelModelo() {
        assertEquals(listOf("Gasolina", "Híbrida"), SpecsRules.fuelOptions(cb190))
        assertEquals(listOf("Eléctrica"), SpecsRules.fuelOptions(eUrban))
        assertEquals(SpecsRules.fuels, SpecsRules.fuelOptions(CatalogReference()))
        assertEquals(184, SpecsRules.fixedDisplacement(cb190))
        assertEquals("Manual", SpecsRules.fixedTransmission(cb190))
        assertFalse(SpecsRules.hasDisplacement(eUrban, null))
        assertFalse(SpecsRules.hasDisplacement(CatalogReference(), "Eléctrica"))
        assertTrue(SpecsRules.hasDisplacement(cb190, "Gasolina"))
    }

    @Test
    fun alGuardarSeEnvianLosDatosQueFijaElCatalogo() {
        // Aunque el formulario traiga otra cilindrada o transmisión, se envía lo que define el modelo.
        val combustion = SpecsRules.build("2026", "150", "Automática", "Gasolina", "  ", cb190, 3)
        assertEquals(VehicleSpecs(2026, 184, "Manual", "Gasolina", null, 3), combustion)
        // Un modelo eléctrico: combustible Eléctrica y sin cilindrada.
        val electrica = SpecsRules.build("", "120", null, null, "Exhibición", eUrban, 0)
        assertEquals(VehicleSpecs(null, null, "Automática", "Eléctrica", "Exhibición", 0), electrica)
        // Sin ficha técnica en el catálogo, elegir Eléctrica también quita la cilindrada.
        assertNull(SpecsRules.build("", "120", null, "Eléctrica", "", CatalogReference(), 0).cilindrada)
        // "Sin registrar" se envía como null.
        assertNull(SpecsRules.build("", "", null, null, "", CatalogReference(), 0).transmision)
    }

    @Test
    fun validaCadaCampoConSuMensaje() {
        val errors = SpecsRules.errors("1800", "6000", "x".repeat(2001), maxYear = 2027)
        assertEquals(setOf("anio", "cilindrada", "descripcion"), errors.keys)
        assertTrue(errors.getValue("anio").contains("2027"))
        assertTrue(SpecsRules.errors("2027", "184", "", 2027).isEmpty())
        assertTrue(SpecsRules.errors("2028", "", "", 2027).containsKey("anio"))
    }

    @Test
    fun elAnioDeLimaSeCalculaDesdeLaHoraDelServidor() {
        // 2026-01-01 03:00 UTC todavía es 31/12/2025 en Lima.
        assertEquals(2025, limaYear(1767236400000))
        assertEquals(2026, limaYear(1767254400000))
    }
}
