# Cambio de contraseña temporal y recuperación de acceso — 30/11/2026

Rama `feature/gutierrez-acceso-movil` (Luciana).

En el backend del equipo, cuando Administración aprueba una recuperación o asigna una contraseña temporal, la cuenta queda con `debe_cambiar_clave`. Mientras no la reemplace, el servidor solo permite:
- `GET /auth/me`
- `GET /auth/perfil`
- `PUT /auth/perfil/clave`
- `POST /auth/logout`
- `POST /auth/login`
- `POST /auth/refresh`

Todo lo demás responde 403. Antes de este cambio, ese trabajador quedaba bloqueado en la app.

## Funcionamiento (igual que la web)
1. **Ingreso:** al iniciar sesión, la app consulta `GET /auth/perfil`. Si `debeCambiarClave` es `true`, solo muestra **«Crea tu contraseña»**, sin módulos.
   - La cuenta compartida de pantalla (`modo` PANTALLA, Vitrina) nunca recibe esta pantalla.
   - Si el perfil no responde, no se bloquea el ingreso, igual que en la web.
2. **Mientras está pendiente:**
   - No se prepara la consulta sin conexión con esa sesión.
   - Se pausa la sincronización automática.
3. **Formulario:** pide la contraseña temporal, la nueva y su confirmación.
   - Una lista muestra cada requisito de `PoliticaClave`: de 12 a 100 caracteres, mayúscula, minúscula, número, símbolo y sin espacios.
   - Antes de enviar se revisa la misma regla, que no contenga el usuario, que sea distinta de la actual y que la confirmación coincida.
4. **Envío:** `PUT /auth/perfil/clave` con `{claveActual, claveNueva}`, los mismos campos que la web.
   - **204:** el servidor cierra la sesión (`sesion_version+1`). La app vuelve al ingreso con «Contraseña actualizada. Ingresa con tu contraseña nueva.».
   - **400, 403 o 429:** se muestra el mensaje del servidor tal cual, por ejemplo «La contraseña actual no coincide» o «Tu contraseña temporal venció…». No se usa el texto genérico de permisos.
5. **Salida:** «Cerrar sesión» sigue disponible en esa pantalla.

## Archivos
| Archivo | Cambio |
|---|---|
| `domain/PasswordPolicy.kt` | Nuevo: regla de contraseña, cuerpo `PasswordChange` y `PasswordChangeRejected` |
| `presentation/session/PasswordChangeScreen.kt` | Nuevo: pantalla «Crea tu contraseña» |
| `domain/Models.kt` | `LogisticsRepository.passwordChangePending()` y `changePassword()`, con valor por defecto para no afectar a otros repositorios ni a las pruebas existentes |
| `data/RemoteRepository.kt` | Detección tras el login y llamada `PUT auth/perfil/clave`, con el mensaje propio del servidor |
| `presentation/LogisticsViewModel.kt` | Estado `passwordChange` y acción `changePassword`. Además, `findOffline` ya no borra el aviso que trae la pantalla de ingreso; antes también se perdía «Sesión cerrada correctamente.» |
| `App.kt` | Muestra la pantalla cuando `passwordChange` es `true` |

## Verificación
- **84 pruebas sin fallos:** las 71 anteriores y 13 nuevas.
  - `PasswordChangeTest`: regla, formulario y ViewModel.
  - `PasswordChangeHttpTest`: contrato HTTP con un servidor local. Cubre la temporal detectada, la normal, la cuenta PANTALLA, los campos y el token del PUT, la temporal vencida (403) y la contraseña actual incorrecta (400).
- `assembleDebug` correcto.
- **Recorrido en el emulador contra el backend del equipo** (b2f0c5f), con la cuenta demo `mramos` marcada como temporal en la base local:
  - Aparece solo «Crea tu contraseña».
  - Con una temporal incorrecta se muestra «La contraseña actual no coincide».
  - Una contraseña débil se rechaza en el teléfono y la lista marca lo que falta.
  - Con una válida vuelve al ingreso con el aviso, y la contraseña nueva entra al inicio de Comercial.
  - Después se restauró la contraseña demo de `mramos`.
- **Observación:** tras varios minutos sin uso, el primer envío desde el emulador mostró «No hay conexión» y al repetirlo funcionó. Es lo mismo que la primera lectura de Llegadas (ver CONEXION-BACKEND-EQUIPO-20261130.md). Conviene comprobarlo en un teléfono real.

## «Olvidé mi contraseña» (solicitud a Administración)
Antes, el botón solo mostraba un texto. Ahora abre `RecoveryDialog`, que funciona igual que la web:
1. Pide el usuario (se trae el que ya se escribió en el ingreso) y el DNI o documento.
2. Si falta alguno, avisa «Escribe tu usuario.» o «Escribe tu DNI o documento.».
3. Envía `POST /auth/recuperacion/solicitar` con `{usuario, documento}`, **sin sesión**, al mismo servidor del ingreso.
4. Muestra el mensaje del servidor, que es el mismo exista o no la cuenta, y la nota «La solicitud vence en 24 horas».
5. Si el servidor responde con error, por ejemplo 429 «Hiciste varias solicitudes seguidas…», se muestra ese texto tal cual.

El estado de esta ventana (`RecoveryState`) va aparte del ingreso, para no mezclar avisos ni la espera.

| Archivo | Cambio |
|---|---|
| `presentation/session/RecoveryDialog.kt` | Nuevo: ventana de dos pasos («Recupera tu acceso» → «Solicitud enviada») |
| `presentation/session/LoginScreen.kt` | El diálogo informativo anterior se reemplaza por `RecoveryDialog` |
| `presentation/LogisticsViewModel.kt` | `recovery`, `requestRecovery`, `closeRecovery` |
| `data/RemoteRepository.kt` | `requestAccessRecovery`, sin token |
| `domain/Models.kt` | `LogisticsRepository.requestAccessRecovery()`, con valor por defecto |
| `domain/PasswordPolicy.kt` | `AccessRecoveryRequest` y `AccessRecoveryRejected` |

**Verificación**
- **89 pruebas sin fallos (5 nuevas):** `AccessRecoveryTest` (campos obligatorios, envío sin iniciar sesión, motivo del 429) y dos casos HTTP en `PasswordChangeHttpTest` (ruta pública sin `Authorization` con usuario y documento recortados, y 429).
- **En el emulador:**
  - Al faltar el DNI avisa antes de enviar.
  - Con `psalazar` y su documento demo, el servidor registró la solicitud y la app mostró «Solicitud enviada».
  - Después se borró esa solicitud de prueba de la base local.

**Observación del entorno:** el primer envío llegó al servidor, pero la app no recibió la respuesta y mostró «No hay conexión…». Al repetirlo funcionó. El backend responde en menos de 0,1 s. Es la misma pérdida de la primera respuesta que se vio en Llegadas y en el cambio de contraseña con el emulador. Hay que comprobarlo en un teléfono real antes de concluir.

## Siguiente
Módulos por permisos en lugar de por nombre de rol, para que los roles nuevos creados en la web funcionen en la app. Pendiente de la decisión del equipo sobre Ensamblaje y Facturación.
