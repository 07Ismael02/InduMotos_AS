package pe.indumotos.mobile

import pe.indumotos.mobile.domain.MotorcycleDraft
import pe.indumotos.mobile.presentation.guides.DraftStatusText
import kotlin.test.*

/** Control de versión de borradores: cada estado del envío se explica con claridad. */
class DraftStatusTextTest {
    private val phone = MotorcycleDraft(1, "Bajaj", "Pulsar NS 200", "Azul", "LXDM26T0000000901", "MOT0000901", "118-2026", "2")
    private val server = phone.copy(color = "Gris", itemDua = "1")

    @Test
    fun alGuardarExplicaQuePasoConElBorrador() {
        assertEquals("Borrador 1 confirmado en el servidor.", DraftStatusText.afterSave(1, null, null))
        assertTrue(DraftStatusText.afterSave(1, "PENDING", null).contains("cuando vuelva la conexión"))
        assertTrue(DraftStatusText.afterSave(1, "CONFLICT", "Otro dispositivo cambió este borrador.").contains("otra persona cambió esta moto"))
        assertEquals("Borrador 2 no se envió: Tu cuenta ya no tiene permiso para registrar fichas.",
            DraftStatusText.afterSave(2, "DENIED", "Tu cuenta ya no tiene permiso para registrar fichas."))
    }

    @Test
    fun cadaMotoMuestraSuEstado() {
        assertEquals("Confirmado en el servidor", DraftStatusText.block(saved = true, state = null, matchesLocal = false))
        assertEquals("Cambios sin guardar", DraftStatusText.block(saved = false, state = "CONFLICT", matchesLocal = false))
        assertEquals("Pendiente de registrar", DraftStatusText.block(false, null, false, empty = true))
        assertEquals("Cambios sin guardar", DraftStatusText.block(false, null, false, empty = false))
        assertTrue(DraftStatusText.isEmpty(MotorcycleDraft(2)))
        assertFalse(DraftStatusText.isEmpty(phone))
        assertTrue(DraftStatusText.block(false, "PENDING", true).contains("se enviará"))
        assertTrue(DraftStatusText.block(false, "CONFLICT", true).contains("otra persona"))
        assertTrue(DraftStatusText.block(false, "DENIED", true).startsWith("No enviado"))
    }

    @Test
    fun unMotorRepetidoSePideCorregirNoDiceQueOtraPersonaLoCambio() {
        val motor = "El número de motor ya figura en otra ficha o borrador."
        assertEquals("Borrador 2 no se envió: $motor Corrígelo y vuelve a guardar.", DraftStatusText.afterSave(2, "CONFLICT", motor))
        assertEquals("Moto 2 · revisa sus datos", DraftStatusText.cardTitle(2, "CONFLICT", motor))
        assertEquals("No enviado · revisa el aviso de arriba", DraftStatusText.block(false, "CONFLICT", true, detail = motor))
        // El control de versión, del teléfono o de la API, sí es "otra persona".
        assertTrue(DraftStatusText.byOtherDevice("Otro dispositivo cambió este borrador. Revisa ambas versiones."))
        assertTrue(DraftStatusText.byOtherDevice("La guía cambió en otro dispositivo. Revisa los borradores antes de volver a guardar."))
        assertFalse(DraftStatusText.byOtherDevice(motor))
    }

    @Test
    fun laTarjetaDeConflictoDiceQueCambio() {
        assertEquals("Moto 1 · otra persona la cambió", DraftStatusText.cardTitle(1, "CONFLICT"))
        assertEquals("Moto 1 · no se pudo enviar", DraftStatusText.cardTitle(1, "DENIED"))
        assertEquals(listOf("color", "ítem DUA"), DraftStatusText.differences(phone, server))
        assertTrue(DraftStatusText.differences(phone, phone).isEmpty())
        assertTrue(DraftStatusText.summary(server).contains("Gris"))
    }
}
