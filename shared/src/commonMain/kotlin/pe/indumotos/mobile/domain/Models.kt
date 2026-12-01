package pe.indumotos.mobile.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class LoginRequest(val nombreUsuario: String, val clave: String)

@Serializable
data class LoginResponse(val accessToken: String, val expiresIn: Long)

@Serializable
data class Access(
    val usuarioId: Long,
    val nombreUsuario: String,
    val rolCodigo: String,
    val permisos: List<Permission>
)

@Serializable
data class Permission(
    val codigo: String,
    val permitido: Boolean,
    val porRol: Boolean = false,
    val excepcion: String? = null
)

@Serializable
data class InventoryPage(
    val items: List<JsonObject>,
    val pagina: Int,
    val totalPaginas: Int,
    val totalElementos: Long
)

data class InventoryFilter(
    val chasis: String = "",
    val marca: String = "",
    val modelo: String = "",
    val color: String = ""
)

// El orden sigue el recorrido de campo: llega la guía, se registran sus
// motocicletas y después se consultan, trasladan y preparan.
enum class Module(val title: String, val permission: String, val description: String) {
    ARRIVALS("Llegadas", "LLEGADAS_REGISTRAR", "Registrar la guía recibida con sus fotos"),
    FICHAS(
        "Fichas de motocicletas",
        "FICHAS_REGISTRAR",
        "Registrar las motos de una guía y reanudar borradores"
    ),
    INVENTORY("Inventario", "INVENTARIO_CONSULTAR", "Buscar una motocicleta por chasis"),
    TRANSFERS("Traslados", READ_LOCATIONS, "Consultar recorrido y trasladar motocicletas"),
    // Mismo nombre que en la web: son los pedidos de motos de las tiendas (/api/v1/solicitudes).
    REQUESTS("Reposición de tienda", READ_REQUESTS, "Crear y atender solicitudes por líneas"),
    // Mismo nombre que la web; solo consulta (/api/v1/comercial/motos).
    SEARCH("Buscar motos", COMMERCIAL_SEARCH, "Consultar dónde está cada moto y si puedes ofrecerla"),
    ASSEMBLY("Ensamblaje", PREPARE_UNITS, "Ver tus motos por armar y guardar su avance")
}

interface LogisticsRepository {
    /** Avisa al servidor que la app sigue en uso (Render gratuito duerme la API tras 15 min sin tráfico). */
    suspend fun keepAlive() {}

    suspend fun arrivals(guide: String): List<JsonObject> =
        error("Consulta de llegadas no disponible")

    suspend fun login(baseUrl: String, user: String, password: String): Access
    suspend fun inventory(filter: InventoryFilter, page: Int): InventoryPage
    suspend fun detail(module: Module, id: Long): JsonObject
    suspend fun submit(path: String, body: JsonObject, method: String = "POST"): JsonObject?
    suspend fun logout()
    fun clearSession()

    /** True si la cuenta ingresó con una contraseña temporal de Administración y debe reemplazarla. */
    fun passwordChangePending(): Boolean = false

    /** Reemplaza la contraseña de la cuenta conectada. Al terminar, el servidor cierra esta sesión. */
    suspend fun changePassword(current: String, new: String): Unit =
        error("Cambio de contraseña no disponible")

    /**
     * Pide a Administración recuperar el acceso (sin sesión). Devuelve el mensaje del servidor, que es el mismo
     * exista o no la cuenta.
     */
    suspend fun requestAccessRecovery(baseUrl: String, user: String, document: String): String =
        error("Recuperación de acceso no disponible")
}

object Rules {
    fun positive(value: String) = value.toLongOrNull()?.let { it > 0 } == true
    fun required(value: String) = value.isNotBlank()
    fun server(value: String) = value.startsWith("http://") || value.startsWith("https://")
}

fun roleLabel(code: String) = when (code) {
    "GERENTE" -> "Gerencia";
    "ADMIN" -> "Administración";
    "ALMACEN" -> "Almacén";
    "INVENTARIOS" -> "Inventarios";
    "COMERCIAL" -> "Comercial";
    "FACTURACION" -> "Facturación";
    "ENSAMBLAJE" -> "Ensamblaje";
    else -> code
}

val PermissionLabels = linkedMapOf(
    "USUARIOS_CREAR" to "Crear cuentas",
    "PERMISOS_ASIGNAR" to "Administrar permisos",
    "LLEGADAS_REGISTRAR" to "Registrar llegadas",
    "FICHAS_REGISTRAR" to "Registrar fichas",
    "FICHAS_EDITAR" to "Editar fichas",
    "INVENTARIO_CONSULTAR" to "Consultar inventario",
    "CATALOGO_GESTIONAR" to "Gestionar catálogo",
    "UBICACIONES_CONSULTAR" to "Consultar ubicaciones",
    "UBICACIONES_REGISTRAR" to "Registrar ubicación inicial",
    "TRASLADOS_REGISTRAR" to "Registrar traslados",
    "SOLICITUDES_CREAR" to "Crear solicitudes",
    "SOLICITUDES_CONSULTAR" to "Consultar solicitudes",
    "SOLICITUDES_AVANZAR" to "Actualizar solicitudes",
    "SOLICITUDES_ANULAR" to "Anular solicitudes",
    "UNIDADES_ASIGNAR" to "Asignar y retirar motocicletas"
)
