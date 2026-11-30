# La app 0.5.0 con el backend del equipo — 30/11/2026

Rama `feature/gutierrez-acceso-movil`, creada desde `feature/ismael-alcance-movil` (5f76bff). **No se modificó código del aplicativo.** Solo se compiló con otra dirección de backend:

```powershell
./gradlew.bat :shared:testAndroidHostTest :androidApp:assembleDebug "-Pindumotos.backendUrl=http://10.0.2.2:8080" --console=plain
```

- **Backend:** el del equipo, `Akatosh4019/BACK-END-INDUMOTOS`, versión `b2f0c5f` (rama de integración del backend del equipo), con perfil `demo` en Docker `127.0.0.1:8080`.
- **Base:** nueva, migrada hasta la V63, con los datos de demostración del equipo.

## Verificación
- **71 pruebas Android Host sin fallos** y `assembleDebug` correcto.
- APK 0.5.0-campo instalado en el emulador Pixel_9a con `install -r`, conservando los datos.
- **Prueba por HTTP**: se llamaron los 47 GET que hace la app, con 5 roles. Se comprobó que cada respuesta tenga los campos obligatorios de los modelos Kotlin.
  - **36 correctas.**
  - 2 dan 404 (ficha ampliada).
  - 9 dan 403 por permisos del rol. La app no muestra esos módulos ni botones (ver la tabla de roles).
- **Recorrido en el emulador:**
  - **Almacén (psalazar):** Llegadas (lista y detalle con la foto de GUIA-DEMO-002), Inventario (48 unidades, ficha, ubicación, recorrido), Traslados (historial) y Solicitudes (lista y detalle). No aparece "Nueva solicitud" porque el rol no tiene SOLICITUDES_CREAR.
  - **Inventarios (rhuaman):** Fichas (guías pendientes, formulario de borrador, selector de marca con el catálogo del equipo, OCR) e Inventario.
  - **Comercial (dvargas):** Solicitudes y el formulario de nueva solicitud con sedes y catálogo. No se envió.
- **Contratos de escritura revisados en el código** (no se ejecutaron, para no crear datos):
  - El borrador de ficha coincide campo por campo con `RegistroGuiaUseCase.Borrador`.
  - "Finalizar" siempre envía `almacenId`, que el backend exige.
  - Registrar una llegada usa `numeroGuia`, `cantidadDeclarada`, `cantidadRecibida`, `observacion` e `imagenes`, igual que `GuiaLlegadaController`.

## Módulos por rol con los permisos del equipo

| Rol | Módulos que muestra la app | Nota |
|---|---|---|
| Almacén | Llegadas, Inventario, Traslados, Solicitudes | Correcto |
| Inventarios | Fichas, Inventario | Correcto |
| Comercial | Solicitudes | Correcto |
| Ensamblaje | Ninguno | En el equipo no tiene SOLICITUDES_CONSULTAR; arma con los pedidos de `/ensamblaje` de la web |
| Facturación | Ninguno | En el equipo no tiene INVENTARIO_CONSULTAR |
| Administración, Vitrina | Ninguno | Usan la web |
| Gerente | — | El rol no existe en el backend del equipo |

## Pendientes encontrados

| # | Qué pasa | Causa | A quién le toca |
|---|---|---|---|
| 1 | La ficha de la moto muestra "No se encontró el registro solicitado." en la sección de fotos | `motocicletas/{id}/ficha-ampliada` no existe en el backend del equipo | Jade (portar ficha ampliada y fotos) |
| 2 | Inventarios no ve la **disponibilidad** de la moto aunque tiene el permiso | `VehicleViewModel.load` pide la disponibilidad después de la ficha ampliada; al fallar esta, no llega a pedirla | Se resuelve con el punto 1 |
| 3 | No se pueden subir ni ver fotos de cada moto | `motocicletas/{id}/fotos` no existe en el backend del equipo | Jade |
| 4 | El control de versión de los borradores (`If-Match`) no tiene efecto | El backend del equipo ignora la cabecera | Jade |
| 5 | Ensamblaje y Facturación no tienen módulos en la app | Permisos del equipo | Decisión del equipo; Luciana ajustará `FieldAccess` si cambia |
| 6 | La primera consulta tras iniciar el backend puede mostrar "No hay conexión" | Las lecturas esperan 5 s (`RemoteRepository`) y el backend recién iniciado tardó más; al reintentar funciona | Observación; en un servidor real conviene revisar ese tiempo |
| 7 | El historial de traslados muestra "Origen #1" y "Destino #3" en lugar del nombre de la sede | La pantalla muestra el id; el backend no envía el nombre del origen | Mejora visual opcional |
| 8 | En el detalle de una solicitud, "Creada" se muestra con la fecha sin formato (ISO) | Formato de la pantalla | Mejora visual opcional |

Las tareas de acceso (pantalla de cambio de la contraseña temporal y envío de la solicitud de recuperación) siguen pendientes. Son las siguientes de esta rama.

## Siguiente
Luciana: pantalla de cambio de contraseña temporal (`GET /auth/perfil` → `debeCambiarClave`, `PUT /auth/perfil/clave`) y "Olvidé mi contraseña" con `POST /auth/recuperacion/solicitar`.
