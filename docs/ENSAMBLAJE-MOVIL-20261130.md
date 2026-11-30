# Módulo «Pedidos de ensamblaje» — 30/11/2026

Rama `feature/gutierrez-acceso-movil` (Luciana). Propuesta, justificación y preguntas al equipo: `propuesta-modulo-ensamblaje-app.md`, compartida con el equipo.

## Por qué
- **Problema confirmado en las entrevistas 3 y 4:** la confirmación del armado llega tarde y hay desfase entre lo físico y lo registrado.
- **Solución:** el mecánico registra el avance desde el taller, en el momento.
- **Encaja con la observación del profesor:** la app es una herramienta de campo.
- **Facturación sigue solo en la web.**

## Qué hace
| Pantalla | Detalle | Backend del equipo |
|---|---|---|
| Pedidos de ensamblaje | Los pedidos del mecánico: marca, modelo, color, chasis completo (para ubicar la caja), estado, quién lo pidió y cuándo. Primero los activos | `GET /api/v1/ensamblaje` |
| Detalle | Abre el pedido y lo marca como visto. Muestra las indicaciones de Facturación | `POST /api/v1/ensamblaje/{id}/vista` |
| Historial | Estados con su responsable, fecha (hora de Lima) y motivo | `GET /api/v1/ensamblaje/{id}/historial` |
| Guardar avance | «En espera», «Armando» o «Armada», con los mismos nombres que la web | `POST /api/v1/ensamblaje/{id}/avance` |

## Reglas
Son las mismas que `FlujoPedidoArmado` del backend. La app las revisa antes de enviar:
- «En espera», o corregir un pedido ya armado, pide **motivo**.
- «Armada» pide marcar «Confirmo que esta moto está completamente armada.». Toda la fila marca la casilla, para que sea más fácil de tocar en el taller.
- Se envían `estadoEsperado` y `actualizadoEn`, lo que el mecánico vio. Si otra persona cambió el pedido, el servidor responde 409. La app muestra ese motivo y vuelve a cargar el estado vigente.
- Si la respuesta de un cambio no llega, pide actualizar el pedido antes de repetir. Mismo criterio que Solicitudes.
- **No incluye** crear pedidos ni enviar reposiciones a Almacén. Eso lo hace Facturación en la web.

## Quién lo ve
- **Lo ve** el rol `ENSAMBLAJE` con el permiso `PREPARACION_ACTUALIZAR`, según `FieldAccess` y el permiso del servidor.
- **No lo ven** Almacén ni Inventarios, aunque en el equipo también tienen ese permiso, porque no arman motos. Tampoco Facturación, Comercial, Vitrina ni Administración.
- Requiere conexión, como Solicitudes y Traslados.
- **Pendiente de confirmar con el responsable del backend:** si el módulo debe abrirse con otro permiso. Ver la pregunta 2 de la propuesta.

## Archivos
| Archivo | Cambio |
|---|---|
| `domain/Assembly.kt` | Nuevo: modelos (`AssemblyOrder`, `AssemblyChange`, `AssemblyEvent`), contrato `AssemblyRepository` y reglas `AssemblyFlow` |
| `data/AssemblyRemoteRepository.kt` | Nuevo: llamadas a `/ensamblaje`, solo con conexión |
| `presentation/assembly/AssemblyViewModel.kt` y `AssemblyScreen.kt` | Nuevos: lista, detalle, guardar avance e historial |
| `domain/Models.kt` | `Module.ASSEMBLY`, «Pedidos de ensamblaje» |
| `domain/FieldAccess.kt` | Ensamblaje incluye el módulo |
| `ui/Components.kt`, `App.kt`, `di/Modules.kt` | Ícono, pantalla y registro en Koin |

## Verificación
- **99 pruebas sin fallos (10 nuevas):**
  - `AssemblyTest`: reglas, orden de la lista, abrir y marcar como visto, cambio inválido no enviado, cambio enviado con lo que vio el mecánico, conflicto 409, y qué roles ven el módulo.
  - `AssemblyHttpTest`: contrato real con un servidor local.
- **Emulador contra el backend del equipo (b2f0c5f):**
  - Facturación (`lcastro`) creó el pedido #1 por la API, igual que la web, para una moto en caja asignada a JORGE FLORES DÍAZ.
  - `jflores` vio el módulo, el pedido y sus indicaciones.
  - Guardó «Armando» y luego «Armada». Sin la confirmación, la app lo frenó.
  - En la base, el pedido quedó TERMINADO y la moto pasó de EN_CAJA a EN_ENSAMBLAJE y luego a ARMADA.
  - Después se borró el pedido de prueba y la moto volvió a EN_CAJA.
- **Observación del entorno:** el primer inicio de sesión tras varios minutos sin uso volvió a dar «No hay conexión» y al repetirlo funcionó. Pasó incluso con la app recién abierta, así que no parece una conexión vieja reutilizada. Hay que comprobarlo en un teléfono real.
