package pe.indumotos.mobile.domain

import kotlinx.serialization.Serializable

@Serializable
data class VehicleSpecs(
    val anio: Int? = null,
    val cilindrada: Int? = null,
    val transmision: String? = null,
    val combustible: String? = null,
    val descripcion: String? = null,
    val version: Long = 0
)

/** Foto propia de la moto: quién la subió y cuándo. */
@Serializable
data class VehiclePhoto(val id: Long, val mime: String, val fecha: String, val autor: String? = null)

/** Reglas de las fotos de cada moto, iguales a las de la API y la web. */
object VehiclePhotoRules {
    const val MAX_PHOTOS = 3
    const val HINT = "Hasta 3 fotos JPG o PNG de hasta 5 MB."
}

/**
 * Lo que la ficha técnica del modelo (Catálogo del sistema web) ya define para todas sus unidades.
 * [transmisionTipo] es el equivalente de [transmision] en las opciones de la ficha ampliada.
 */
@Serializable
data class CatalogReference(
    val motorizacion: String? = null,
    val cilindrada: Int? = null,
    val transmision: String? = null,
    val transmisionTipo: String? = null
) {
    val electric: Boolean get() = motorizacion == "ELECTRICA"
    val combustion: Boolean get() = motorizacion == "COMBUSTION"
    val isEmpty: Boolean get() = motorizacion == null && cilindrada == null && transmision == null
}

@Serializable
data class VehicleCard(
    val datos: VehicleSpecs = VehicleSpecs(),
    val fotos: List<VehiclePhoto> = emptyList(),
    /** Ficha técnica del modelo en el catálogo. */
    val catalogo: CatalogReference = CatalogReference(),
    /** Quién guardó las características por última vez (null si aún no se registran). */
    val actualizadoPor: String? = null,
    val actualizadoEn: String? = null,
    /** Explica si lo guardado ya no coincide con el catálogo del modelo. */
    val aviso: String? = null
)

/** Un guardado de la ficha ampliada: cómo quedó, quién lo hizo y cuándo. */
@Serializable
data class VehicleChange(val datos: VehicleSpecs, val actor: String, val fecha: String)

/**
 * Reglas de la ficha ampliada, iguales a las de la API y la web:
 * todo es opcional, y lo que define el catálogo del modelo no se puede contradecir.
 */
object SpecsRules {
    val transmissions = listOf("Manual", "Automática", "Semiautomática")
    val fuels = listOf("Gasolina", "Eléctrica", "Híbrida")
    const val ELECTRIC = "Eléctrica"
    const val MIN_YEAR = 1900
    const val MAX_DESCRIPTION = 2000

    /** Combustibles posibles según la motorización del modelo. */
    fun fuelOptions(model: CatalogReference): List<String> = when {
        model.electric -> listOf(ELECTRIC)
        model.combustion -> listOf("Gasolina", "Híbrida")
        else -> fuels
    }

    fun fixedFuel(model: CatalogReference): String? = if (model.electric) ELECTRIC else null
    fun fixedTransmission(model: CatalogReference): String? = model.transmisionTipo
    fun fixedDisplacement(model: CatalogReference): Int? = model.cilindrada

    /** Una moto eléctrica (por catálogo o por el combustible elegido) no tiene cilindrada. */
    fun hasDisplacement(model: CatalogReference, fuel: String?): Boolean = !model.electric && fuel != ELECTRIC

    /** Errores por campo ("anio", "cilindrada", "descripcion"); vacío si todo está bien. */
    fun errors(year: String, displacement: String, description: String, maxYear: Int): Map<String, String> {
        val errors = linkedMapOf<String, String>()
        val y = year.trim()
        if (y.isNotEmpty() && (y.toIntOrNull() == null || y.toInt() !in MIN_YEAR..maxYear))
            errors["anio"] = "Escribe un año entre $MIN_YEAR y $maxYear."
        val cc = displacement.trim()
        if (cc.isNotEmpty() && (cc.toIntOrNull() == null || cc.toInt() !in 1..5000))
            errors["cilindrada"] = "Escribe una cilindrada entre 1 y 5000 cc."
        if (description.trim().length > MAX_DESCRIPTION)
            errors["descripcion"] = "La descripción admite hasta $MAX_DESCRIPTION caracteres."
        return errors
    }

    /** Arma lo que se guarda: los datos fijados por el catálogo se envían tal como los define. */
    fun build(
        year: String, displacement: String, transmission: String?, fuel: String?, description: String,
        model: CatalogReference, version: Long
    ): VehicleSpecs {
        val finalFuel = fixedFuel(model) ?: fuel?.takeIf { it.isNotBlank() }
        val cc = when {
            !hasDisplacement(model, finalFuel) -> null
            fixedDisplacement(model) != null -> fixedDisplacement(model)
            else -> displacement.trim().toIntOrNull()
        }
        return VehicleSpecs(
            anio = year.trim().toIntOrNull(),
            cilindrada = cc,
            transmision = fixedTransmission(model) ?: transmission?.takeIf { it.isNotBlank() },
            combustible = finalFuel,
            descripcion = description.trim().ifEmpty { null },
            version = version
        )
    }
}

@Serializable
data class VehicleAvailability(
    val id: Long,
    val chasis: String,
    val marca: String,
    val modelo: String,
    val color: String,
    val ubicacion: String? = null,
    val estado: String,
    val motivo: String,
    val actualizadoEn: String? = null,
    val registradoPor: String? = null,
    val puedeOfrecerse: Boolean = false
)

interface VehicleRepository {
    suspend fun journey(id: Long): kotlinx.serialization.json.JsonObject
    suspend fun card(id: Long): VehicleCard
    suspend fun save(id: Long, specs: VehicleSpecs): VehicleCard
    suspend fun history(id: Long): List<VehicleChange>
    suspend fun photo(id: Long, photo: Long): ByteArray
    suspend fun addPhoto(id: Long, photo: GuidePhoto): VehicleCard
    suspend fun removePhoto(id: Long, photo: Long): VehicleCard
    suspend fun availability(id: Long): VehicleAvailability
    suspend fun changeAvailability(id: Long, state: String, reason: String): VehicleAvailability
}
