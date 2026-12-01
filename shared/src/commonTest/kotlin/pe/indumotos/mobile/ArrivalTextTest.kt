package pe.indumotos.mobile

import kotlinx.serialization.json.Json
import kotlin.test.*
import pe.indumotos.mobile.domain.*

/** Llegadas en el móvil muestra lo mismo que la web: todas las guías, estado legible y quién confirmó. */
class ArrivalTextTest {
    private fun arrival(declared: Int, received: Int, state: String = "PENDIENTE") =
        Arrival(1, "T001-00012345", "2026-12-01T10:00:00-05:00", declared, received, "rquispe", null, state)

    @Test
    fun elFiltroPorDefectoDeLaWebEsTodas() {
        assertEquals("" to "Todas", ArrivalText.filters.first())
        assertEquals(listOf("", "PENDIENTE", "CONFIRMADA"), ArrivalText.filters.map { it.first })
    }

    @Test
    fun elEstadoSeMuestraComoEnLaWeb() {
        assertEquals("Pendiente", ArrivalText.state("PENDIENTE"))
        assertEquals("Confirmada", ArrivalText.state("CONFIRMADA"))
    }

    @Test
    fun soloAvisaCuandoLoRecibidoNoCoincideConLaGuia() {
        assertNull(ArrivalText.difference(arrival(2, 2)))
        assertEquals("Se recibieron 1 menos de lo declarado en la guía.", ArrivalText.difference(arrival(3, 2)))
        assertEquals("Se recibieron 2 más de lo declarado en la guía.", ArrivalText.difference(arrival(1, 3)))
        assertEquals("Declaradas: 3 · Recibidas: 2", ArrivalText.quantities(arrival(3, 2)))
    }

    @Test
    fun elDetalleTraeQuienConfirmoLaGuia() {
        val json = Json { ignoreUnknownKeys = true }
        val detail = json.decodeFromString<ArrivalDetail>(
            """{"llegada":{"id":1,"numeroGuia":"G1","fechaLlegada":"2026-12-01T10:00:00-05:00","receptorUsuario":"rquispe",
               "cantidadDeclarada":2,"cantidadRecibida":2,"observacion":null,"estadoRegistro":"CONFIRMADA"},
               "fichas":[],"cantidadFichas":0,"diferenciaInformativa":2,
               "confirmadoPor":"rhuaman","confirmadoEn":"2026-12-01T11:00:00-05:00"}"""
        )
        assertEquals("rhuaman", detail.confirmadoPor)
        assertEquals("2026-12-01T11:00:00-05:00", detail.confirmadoEn)
        // Una respuesta sin esos campos (guía pendiente) sigue funcionando.
        val pending = json.decodeFromString<ArrivalDetail>(
            """{"llegada":{"id":2,"numeroGuia":"G2","fechaLlegada":"2026-12-01T10:00:00-05:00","cantidadDeclarada":1,"cantidadRecibida":1},
               "fichas":[],"cantidadFichas":0,"diferenciaInformativa":1}"""
        )
        assertNull(pending.confirmadoPor)
    }
}
