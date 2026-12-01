package pe.indumotos.mobile.domain

import kotlinx.serialization.Serializable

/** Permiso de «Buscar motos» (mismo código que la web y el backend). */
const val COMMERCIAL_SEARCH = "COMERCIAL_BUSCAR"

/** Moto tal como la devuelve /api/v1/comercial/motos (mismo contrato que MotoComercial de la web). */
@Serializable
data class CommercialBike(
    val id: Long,
    val marca: String,
    val modelo: String,
    val color: String,
    val chasis: String,
    val numeroMotor: String = "",
    val dua: String = "",
    val itemDua: String = "",
    val ubicacion: String? = null,
    val preparacion: String = "SIN_CONFIRMAR",
    val disponibilidad: String = "DISPONIBLE",
    val motivo: String = "",
    val actualizadoEn: String? = null
)

@Serializable
data class CommercialPage(val items: List<CommercialBike>, val pagina: Int, val totalElementos: Long)

@Serializable
data class CommercialOption(val marca: String, val modelo: String, val color: String)

@Serializable
data class CommercialPlace(val id: Long, val nombre: String)

data class CommercialFilter(
    val chasis: String = "",
    val marca: String = "",
    val modelo: String = "",
    val color: String = "",
    val ubicacionId: Long? = null
)

interface CommercialRepository {
    suspend fun search(filter: CommercialFilter, page: Int): CommercialPage
    suspend fun options(): List<CommercialOption>
    suspend fun places(): List<CommercialPlace>
}

/** Mismos textos que «Buscar motos» de la web (buscar.page.ts y nombreEstado). */
object CommercialText {
    /** Igual que ReglasVenta.TAMANO de la API. */
    const val PAGE_SIZE = 10

    private val names = mapOf(
        "VENDIDA" to "Vendida", "EN_CAJA" to "En caja", "EN_ESPERA" to "En espera", "EN_ENSAMBLAJE" to "En ensamblaje",
        "ARMADA" to "Armada", "SIN_CONFIRMAR" to "Sin confirmar", "DISPONIBLE" to "Disponible", "ASIGNADA" to "Comprometida",
        "BLOQUEADA" to "Bloqueada", "EN_REVISION" to "En revisión", "EN_TRANSITO" to "En tránsito",
        "SIN_UBICACION" to "Sin ubicación confirmada"
    )

    fun name(value: String) = names[value] ?: value

    /** Estado visible de la tarjeta. */
    fun state(m: CommercialBike): String =
        if (m.disponibilidad != "DISPONIBLE") name(m.disponibilidad)
        else mapOf("EN_CAJA" to "En almacén", "EN_ESPERA" to "En espera", "EN_ENSAMBLAJE" to "Armando")[m.preparacion] ?: "Disponible"

    /** Condición física de la moto. */
    fun condition(m: CommercialBike): String = mapOf(
        "EN_CAJA" to "En caja", "ARMADA" to "Armada", "EN_ESPERA" to "En espera", "EN_ENSAMBLAJE" to "Armando"
    )[m.preparacion] ?: "Por confirmar"

    fun summary(m: CommercialBike): String = when {
        m.disponibilidad == "VENDIDA" -> "Tiene una venta confirmada. Consulta su ubicación y avance de ensamblaje."
        m.disponibilidad != "DISPONIBLE" -> "Esta unidad no está disponible para una nueva venta."
        else -> mapOf(
            "EN_CAJA" to "En caja y disponible para venta. Necesita ensamblaje antes de entregarla armada.",
            "ARMADA" to "Armada y disponible para venta.",
            "EN_ESPERA" to "El pedido de ensamblaje está en espera.",
            "EN_ENSAMBLAJE" to "Se está realizando el ensamblaje de esta moto."
        )[m.preparacion] ?: "Disponible para venta. Falta confirmar si está en caja o armada."
    }

    /** El motivo del bloqueo solo se muestra cuando la moto no se puede ofrecer. */
    fun blockReason(m: CommercialBike): String? =
        m.motivo.takeIf { m.disponibilidad !in setOf("DISPONIBLE", "VENDIDA") && it.isNotBlank() && it != "Sin bloqueo registrado" }

    fun location(m: CommercialBike) = m.ubicacion?.takeIf { it.isNotBlank() } ?: "Sin ubicación confirmada"

    fun available(m: CommercialBike) = m.disponibilidad == "DISPONIBLE"

    fun identification(m: CommercialBike) = listOf(
        "Marca" to m.marca, "Modelo" to m.modelo, "Color" to m.color, "Chasis" to m.chasis,
        "Motor" to m.numeroMotor, "DUA" to m.dua, "Ítem DUA" to m.itemDua
    ).filter { it.second.isNotBlank() }

    /** Opciones encadenadas: los modelos dependen de la marca y los colores del modelo. */
    fun brands(o: List<CommercialOption>) = o.map { it.marca }.distinct().sorted()
    fun models(o: List<CommercialOption>, brand: String) =
        o.filter { brand.isBlank() || it.marca == brand }.map { it.modelo }.distinct().sorted()
    fun colors(o: List<CommercialOption>, brand: String, model: String) =
        o.filter { (brand.isBlank() || it.marca == brand) && (model.isBlank() || it.modelo == model) }
            .map { it.color }.distinct().sorted()
}
