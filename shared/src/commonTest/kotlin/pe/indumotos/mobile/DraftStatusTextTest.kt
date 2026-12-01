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
        assertTrue(DraftStatusText.afterSave(1, "CONFLICT", "x").contains("otra persona cambió esta moto"))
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
    fun laTarjetaDeConflictoDiceQueCambio() {
        assertEquals("Moto 1 · otra persona la cambió", DraftStatusText.cardTitle(1, "CONFLICT"))
        assertEquals("Moto 1 · no se pudo enviar", DraftStatusText.cardTitle(1, "DENIED"))
        assertEquals(listOf("color", "ítem DUA"), DraftStatusText.differences(phone, server))
        assertTrue(DraftStatusText.differences(phone, phone).isEmpty())
        assertTrue(DraftStatusText.summary(server).contains("Gris"))
    }
}
