package pe.indumotos.mobile.domain

import kotlinx.serialization.Serializable

/** Permiso del mecánico para guardar el avance del armado (mismo código que la web y el backend). */
const val PREPARE_UNITS = "PREPARACION_ACTUALIZAR"

/** Facturación coordina los pedidos de armado: en el móvil solo sigue su avance (mismo permiso que la web). */
const val COORDINATE_ASSEMBLY = "VENTA_ATENDER"

/** Pedido de ensamblaje de una moto en caja (GET /api/v1/ensamblaje). Facturación lo crea en la web. */
@Serializable
data class AssemblyOrder(
    val id: Long,
    val motocicletaId: Long,
    val marca: String = "",
    val modelo: String = "",
    val color: String = "",
    /** Chasis completo: el mecánico lo necesita para ubicar la caja. */
    val chasis: String = "",
    val mecanico: String = "",
    val estado: String,
    val observacion: String? = null,
    val solicitante: String? = null,
    val fecha: String? = null,
    val reposicionId: Long? = null,
    val actualizadoEn: String? = null,
    val vistoPor: String? = null,
    val vistoEn: String? = null
)

/**
 * Cuerpo de POST /api/v1/ensamblaje/{id}/avance. {@code estadoEsperado} y {@code actualizadoEn} son los que el
 * mecánico vio: si otra persona cambió el pedido, el servidor responde 409 en lugar de pisar ese cambio.
 */
@Serializable
data class AssemblyChange(
    val estado: String,
    val estadoEsperado: String,
    val actualizadoEn: String?,
    val confirmarTerminada: Boolean,
    val motivo: String
)

@Serializable
data class AssemblyEvent(
    val estado: String,
    val actor: String? = null,
    val motivo: String? = null,
    val fecha: String? = null
)

interface AssemblyRepository {
    /** Los pedidos que el servidor deja ver a esta cuenta (al mecánico, solo los suyos). */
    suspend fun orders(): List<AssemblyOrder>

    /** Abre el pedido; si lo abre su mecánico, el servidor lo registra como visto. */
    suspend fun open(id: Long): AssemblyOrder
    suspend fun history(id: Long): List<AssemblyEvent>
    suspend fun advance(id: Long, change: AssemblyChange)
}

/**
 * Reglas del pedido según el backend (FlujoPedidoArmado), para avisar antes de enviar:
 * PENDIENTE ⇄ EN_PROCESO → TERMINADO. Dejarlo en espera o corregir uno terminado pide motivo;
 * terminarlo pide confirmar que la moto quedó completamente armada.
 */
object AssemblyFlow {
    const val WAITING = "PENDIENTE"
    const val IN_PROGRESS = "EN_PROCESO"
    const val DONE = "TERMINADO"

    /** Estados que el mecánico puede elegir, con el mismo nombre que la web. */
    val choices = listOf(WAITING, IN_PROGRESS, DONE)

    fun label(state: String): String = when (state) {
        "PENDIENTE", "EN_ESPERA" -> "En espera"
        "EN_PROCESO" -> "Armando"
        "TERMINADO" -> "Armada"
        "CANCELADO" -> "Cancelado"
        else -> state
    }

    /** Lo que la web preselecciona: un pedido EN_ESPERA se muestra como «En espera». */
    fun initialChoice(current: String): String = if (current == "EN_ESPERA") WAITING else current

    fun editable(current: String) = current in setOf("PENDIENTE", "EN_ESPERA", "EN_PROCESO", "TERMINADO")

    fun needsReason(current: String, chosen: String) = current == DONE || chosen == WAITING

    /** Primer problema del cambio, o null si se puede enviar. */
    fun problem(current: String, chosen: String, reason: String, confirmed: Boolean): String? = when {
        !editable(current) -> "Este pedido ya no se puede cambiar."
        chosen !in choices -> "Elige un estado."
        chosen == current -> "Elige un estado distinto al actual."
        needsReason(current, chosen) && reason.isBlank() ->
            "Escribe el motivo para dejarla en espera o corregir el estado."
        reason.trim().length > 1000 -> "El motivo admite hasta 1000 caracteres."
        chosen == DONE && !confirmed -> "Marca la confirmación solo si esta moto está completamente armada."
        else -> null
    }
}

/** Datos de un pedido como los muestra la tabla de Ensamblaje en la web. */
object AssemblyText {
    /** Lectura: si el mecánico ya abrió el pedido. */
    fun reading(order: AssemblyOrder): String? =
        if (order.vistoEn != null) "Visto · " + limaTimestamp(order.vistoEn)
        else if (order.mecanico.isNotBlank()) "Sin ver" else null

    /** Estado guardado: cuándo se guardó el último cambio. */
    fun saved(order: AssemblyOrder): String? = order.actualizadoEn?.let { "Estado guardado · " + limaTimestamp(it) }

    fun details(order: AssemblyOrder): List<String> = listOfNotNull(
        order.mecanico.takeIf { it.isNotBlank() }?.let { "Mecánico: $it" },
        reading(order),
        saved(order),
        "Indicaciones: " + (order.observacion?.takeIf { it.isNotBlank() } ?: "Sin observación") +
            (order.reposicionId?.let { " · Reposición #$it" } ?: "")
    )
}
