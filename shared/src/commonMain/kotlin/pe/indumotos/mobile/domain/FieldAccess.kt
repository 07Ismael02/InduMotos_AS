package pe.indumotos.mobile.domain

/**
 * Módulos de campo que el aplicativo ofrece a cada rol.
 *
 * El servidor concede permisos amplios porque la web los usa todos; el móvil
 * solo muestra lo que cada puesto hace en el almacén o la tienda. Un módulo
 * aparece si pertenece al rol y, además, el servidor concede su permiso.
 * Administración gestiona personal y permisos desde la web: no tiene módulos.
 */
object FieldAccess {
    private val byRole: Map<String, Set<Module>> = mapOf(
        "ALMACEN" to setOf(Module.ARRIVALS, Module.INVENTORY, Module.TRANSFERS, Module.REQUESTS),
        "INVENTARIOS" to setOf(Module.FICHAS, Module.INVENTORY),
        // El vendedor en tienda: pedir motos (Reposición de tienda) y ver dónde está cada una (Buscar motos).
        "COMERCIAL" to setOf(Module.REQUESTS, Module.SEARCH),
        // El mecánico confirma el armado desde el taller (pedidos de ensamblaje de /api/v1/ensamblaje).
        "ENSAMBLAJE" to setOf(Module.REQUESTS, Module.ASSEMBLY),
        // Facturación: consulta motos (Buscar motos), sigue el armado (Ensamblaje) y las reposiciones; vender y
        // registrar pagos sigue en la web. Inventario no aplica: la API no le da INVENTARIO_CONSULTAR.
        "FACTURACION" to setOf(Module.REQUESTS, Module.SEARCH, Module.ASSEMBLY),
        "GERENTE" to setOf(Module.INVENTORY, Module.TRANSFERS, Module.REQUESTS)
    )

    fun belongsToRole(role: String, module: Module): Boolean =
        module in byRole[role].orEmpty()

    /** Describe el módulo según lo que la cuenta realmente puede hacer en él. */
    fun description(module: Module, allowed: (String) -> Boolean): String = when (module) {
        Module.ARRIVALS ->
            if (allowed(module.permission)) module.description else "Consultar las guías recibidas"
        Module.TRANSFERS ->
            if (allowed(TRANSFER_UNITS)) module.description else "Consultar ubicación y recorrido de cada moto"
        Module.REQUESTS -> when {
            // Mismos textos que las tarjetas de inicio de la web.
            allowed(ADVANCE_REQUESTS) || allowed(ASSIGN_UNITS) -> "Atender solicitudes: asigna los chasis y confirma cuando esté todo preparado"
            allowed(CREATE_REQUESTS) -> "Pedir motos para tu tienda y confirmar cuando lleguen"
            allowed(CANCEL_REQUESTS) -> "Seguir solicitudes y autorizar anulaciones"
            else -> "Consultar el avance de las solicitudes"
        }
        Module.ASSEMBLY ->
            if (allowed(PREPARE_UNITS)) module.description else "Seguir el avance de los pedidos de armado"
        else -> module.description
    }
}
