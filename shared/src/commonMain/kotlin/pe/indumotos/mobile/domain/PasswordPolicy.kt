package pe.indumotos.mobile.domain

import kotlinx.serialization.Serializable

/** Cuerpo de PUT /api/v1/auth/perfil/clave (mismos nombres que la web). */
@Serializable
data class PasswordChange(val claveActual: String, val claveNueva: String)

/** El servidor rechazó el cambio con un motivo que se muestra tal cual al trabajador. */
class PasswordChangeRejected(message: String) : Exception(message)

/** Cuerpo de POST /api/v1/auth/recuperacion/solicitar (mismos nombres que la web). */
@Serializable
data class AccessRecoveryRequest(val usuario: String, val documento: String)

/** La solicitud de recuperación no se pudo enviar; el mensaje se muestra tal cual. */
class AccessRecoveryRejected(message: String) : Exception(message)

/**
 * Misma política de contraseñas que el backend (PoliticaClave): de 12 a 100 caracteres, con mayúscula,
 * minúscula, número y símbolo, sin espacios y sin el usuario de la cuenta. El móvil la comprueba antes de
 * enviar para avisar al momento; la decisión final sigue siendo del servidor (que además revisa el nombre).
 */
object PasswordPolicy {
    const val MINIMUM = 12
    const val MAXIMUM = 100
    const val MESSAGE =
        "La contraseña debe tener de 12 a 100 caracteres, con mayúscula, minúscula, número y símbolo, sin espacios"
    const val PERSONAL = "La contraseña no debe contener el nombre ni el usuario de la cuenta"

    /** Requisitos visibles en la pantalla, cada uno con si ya se cumple. */
    fun checks(password: String): List<Pair<String, Boolean>> = listOf(
        "De $MINIMUM a $MAXIMUM caracteres" to (password.length in MINIMUM..MAXIMUM),
        "Una letra mayúscula" to password.any { it.isUpperCase() },
        "Una letra minúscula" to password.any { it.isLowerCase() },
        "Un número" to password.any { it.isDigit() },
        "Un símbolo (por ejemplo ! # \$ % -)" to password.any { !it.isLetterOrDigit() && !it.isWhitespace() },
        "Sin espacios" to (password.isNotEmpty() && password.none { it.isWhitespace() })
    )

    fun meets(password: String): Boolean = checks(password).all { it.second }

    /** True si contiene el usuario o una palabra de 4 letras o más del nombre, sin distinguir tildes. */
    fun containsPersonalData(password: String, vararg personal: String?): Boolean {
        val text = normalize(password)
        return personal.filterNotNull().any { value ->
            normalize(value).split(Regex("[^a-z0-9]+")).any { it.length >= 4 && text.contains(it) }
        }
    }

    /** Primer problema del formulario de cambio, o null si se puede enviar al servidor. */
    fun problem(current: String, new: String, confirmation: String, user: String): String? = when {
        current.isBlank() -> "Escribe la contraseña temporal que te entregó Administración"
        !meets(new) -> MESSAGE
        containsPersonalData(new, user) -> PERSONAL
        new == current -> "La contraseña nueva debe ser distinta de la actual"
        new != confirmation -> "La confirmación no coincide con la contraseña nueva"
        else -> null
    }

    private fun normalize(value: String): String = buildString {
        value.lowercase().forEach { c ->
            append(
                when (c) {
                    'á', 'à', 'ä', 'â' -> 'a'
                    'é', 'è', 'ë', 'ê' -> 'e'
                    'í', 'ì', 'ï', 'î' -> 'i'
                    'ó', 'ò', 'ö', 'ô' -> 'o'
                    'ú', 'ù', 'ü', 'û' -> 'u'
                    'ñ' -> 'n'
                    else -> c
                }
            )
        }
    }
}
