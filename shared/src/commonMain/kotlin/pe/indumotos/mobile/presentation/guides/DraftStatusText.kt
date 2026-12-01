package pe.indumotos.mobile.presentation.guides

import pe.indumotos.mobile.domain.MotorcycleDraft

/**
 * Textos del envío de borradores, para que la persona sepa siempre qué pasó con cada moto:
 * confirmada en el servidor, pendiente de envío (sin conexión) o no enviada porque otra persona
 * la cambió (control de versión If-Match) o porque la cuenta no puede enviarla.
 */
internal object DraftStatusText {
    const val PENDING = "PENDING"
    const val CONFLICT = "CONFLICT"
    const val DENIED = "DENIED"

    /** Mensaje tras pulsar "Guardar borrador"; [state] es el estado local (null si ya quedó en el servidor). */
    fun afterSave(position: Int, state: String?, detail: String?): String = when (state) {
        null -> "Borrador $position confirmado en el servidor."
        PENDING -> "Borrador $position guardado en el teléfono. Se enviará solo cuando vuelva la conexión."
        CONFLICT -> if (byOtherDevice(detail))
            "Borrador $position no se envió: otra persona cambió esta moto. Revisa el aviso en rojo de arriba y elige qué datos conservar."
        else "Borrador $position no se envió: ${detail ?: "revisa sus datos."} Corrígelo y vuelve a guardar."
        else -> "Borrador $position no se envió: ${detail ?: "revisa el aviso en rojo de arriba."}"
    }

    /** Estado que se muestra debajo de cada moto del formulario; [empty] si aún no se escribió nada. */
    fun block(saved: Boolean, state: String?, matchesLocal: Boolean, empty: Boolean = false, detail: String? = null): String = when {
        saved -> "Confirmado en el servidor"
        empty && state == null -> "Pendiente de registrar"
        !matchesLocal -> "Cambios sin guardar"
        state == PENDING -> "Guardado en el teléfono · se enviará al recuperar la conexión"
        state == CONFLICT && byOtherDevice(detail) -> "No enviado · otra persona cambió esta moto (revisa el aviso de arriba)"
        else -> "No enviado · revisa el aviso de arriba"
    }

    fun cardTitle(position: Int, state: String, detail: String? = null): String = when {
        state == CONFLICT && byOtherDevice(detail) -> "Moto $position · otra persona la cambió"
        state == CONFLICT -> "Moto $position · revisa sus datos"
        else -> "Moto $position · no se pudo enviar"
    }

    /**
     * El rechazo fue por el control de versión (otro dispositivo guardó antes), no por un dato inválido
     * como un chasis o motor repetido. Lo dicen tanto el teléfono como la API.
     */
    fun byOtherDevice(detail: String?): Boolean = detail == null || detail.contains("otro dispositivo", ignoreCase = true)

    /** Campos en los que difieren la copia del teléfono y la del servidor. */
    fun differences(phone: MotorcycleDraft, server: MotorcycleDraft): List<String> = listOfNotNull(
        "marca".takeIf { phone.marca != server.marca },
        "modelo".takeIf { phone.modelo != server.modelo },
        "color".takeIf { phone.color != server.color },
        "chasis".takeIf { phone.chasisCompleto != server.chasisCompleto },
        "motor".takeIf { phone.numeroMotor != server.numeroMotor },
        "DUA".takeIf { phone.dua != server.dua },
        "ítem DUA".takeIf { phone.itemDua != server.itemDua }
    )

    /** La moto todavía no tiene ningún dato escrito. */
    fun isEmpty(d: MotorcycleDraft): Boolean = listOf(d.marca, d.modelo, d.color, d.chasisCompleto, d.numeroMotor, d.dua, d.itemDua)
        .all { it.isBlank() }

    fun summary(d: MotorcycleDraft): String =
        "${d.marca} ${d.modelo} · ${d.color} · ${d.chasisCompleto} · ${d.numeroMotor} · DUA ${d.dua} ítem ${d.itemDua}"
}
