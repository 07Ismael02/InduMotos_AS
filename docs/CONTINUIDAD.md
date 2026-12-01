# Pedidos de ensamblaje en la app — 30/11/2026

Rama feature/gutierrez-acceso-movil (Luciana), sin publicar. Nuevo módulo «Pedidos de ensamblaje» para el rol Ensamblaje (PREPARACION_ACTUALIZAR): ver sus pedidos y guardar En espera, Armando o Armada con /api/v1/ensamblaje del backend del equipo, sin cambios de backend. 99 pruebas aprobadas; recorrido completo en el emulador contra b2f0c5f, con el pedido de prueba borrado después. Detalle en ENSAMBLAJE-MOVIL-20261130.md. Pendiente: confirmar con el responsable del backend el permiso y el contrato, y el visto bueno de Ismael.

# Recuperación de acceso — 30/11/2026

Rama feature/gutierrez-acceso-movil (Luciana), sin publicar. «Olvidé mi contraseña» envía usuario y documento con POST /auth/recuperacion/solicitar, sin sesión, y muestra el mensaje del servidor, igual que la web. 89 pruebas aprobadas; probado en el emulador contra b2f0c5f y se borró la solicitud de prueba. En el emulador, la primera respuesta tras un rato sin uso a veces se pierde; hay que comprobarlo en un teléfono real. Detalle en CAMBIO-CLAVE-TEMPORAL-20261130.md. Siguiente: módulos por permisos (pendiente de la decisión sobre Ensamblaje y Facturación).

# Cambio de contraseña temporal — 30/11/2026

Rama feature/gutierrez-acceso-movil (Luciana), sin publicar. Si GET /auth/perfil indica debeCambiarClave, la app solo muestra «Crea tu contraseña» y envía PUT /auth/perfil/clave {claveActual, claveNueva}. Al aceptarse vuelve al ingreso con aviso, igual que la web. 84 pruebas aprobadas (13 nuevas); recorrido completo en el emulador contra el backend del equipo b2f0c5f, con la cuenta demo restaurada después. Detalle en CAMBIO-CLAVE-TEMPORAL-20261130.md. Siguiente: «Olvidé mi contraseña» con POST /auth/recuperacion/solicitar.

# Conexión con el backend del equipo — 30/11/2026

Rama feature/gutierrez-acceso-movil (Luciana), desde feature/ismael-alcance-movil 5f76bff, sin publicar y sin cambios de código. APK 0.5.0-campo compilado con -Pindumotos.backendUrl=http://10.0.2.2:8080 contra el backend del equipo b2f0c5f (V63, datos demo). 71 pruebas aprobadas; install -r en el emulador; recorridos de Almacén, Inventarios y Comercial correctos. Falta en el backend del equipo: ficha ampliada, fotos por moto e If-Match. Detalle en CONEXION-BACKEND-EQUIPO-20261130.md. Siguiente: cambio de contraseña temporal y solicitud de recuperación en la app.

# Offline, estructura y entrega 0.5.0 — 28/11/2026 (noche)

Rama feature/ismael-alcance-movil. Offline con las mismas reglas que online: permiso FICHAS_REGISTRAR y duplicados de chasis/motor contra inventario descargado y otros borradores (0599205), módulos por rol también sin conexión (ba63884), ediciones que requieren servidor ocultas offline (23ca71d). Refactor fe7a56e..3f1696e sin cambios de comportamiento. APK 0.5.0-campo de 3f1696e en entregables/android (build-050.json), instalado con install -r y firma original. 71 pruebas móviles aprobadas. Siguiente: recorrido físico por rol (Inventarios fichas y finalización, Comercial, Ensamblaje, Almacén traslado, Gerente anulación) y prueba offline en Samsung.

# Roles, Gerente y duplicados — 28/11/2026 (tarde)

Móvil feature/ismael-alcance-movil hasta 5e211c7; backend feature/ismael-rol-gerente (78765ff, edb72e0, docs 2d1114b), ambos sin publicar. Cada rol ve solo sus módulos de campo; GERENTE creado con V35 y ADMIN reducido a personal; V36 impide guía y motor repetidos. Base local indumotos_evolucion_20261124 respaldada (output/respaldos, 32 tablas) y migrada por la imagen indumotos-evolucion:edb72e0 en indumotos-usb-defensa-api; el contenedor anterior quedó detenido como indumotos-usb-defensa-api-67e54f2. Cuenta gerente.indumotos (id 11) creada por el responsable con su contraseña. 67 pruebas móviles y 126 backend aprobadas; recorridos de Gerente y guía duplicada comprobados en Samsung. Detalle en ROL-GERENTE-Y-ALCANCE-MOVIL.md. Siguiente: revisión del responsable, nota a Roberto, push solo con autorización.

Excel: libro preparado con tres entradas de bitácora del 28/11 en SCRUM S2 19-11-2026 (filas 73–75; sin cambios de estados ni fórmulas; verificado en Excel) en output/Excel-Sprint2-20261128. La cuenta conectada no puede editar el archivo de Drive: Roberto debe subirlo como nueva versión. No declarar el Excel actualizado hasta confirmarlo.

# Alcance móvil y rol Gerente — 28/11/2026

Rama feature/ismael-alcance-movil desde a96d27c (sin publicar). Observación del profesor: Administración tenía demasiados permisos y el móvil copiaba la web. Se retiraron del móvil cuentas/permisos, ventas/pagos y gestión de catálogo (lectura conservada), se reconoce GERENTE y se ordenan los módulos desde Llegadas. Ver ROL-GERENTE-Y-ALCANCE-MOVIL.md. Verificado: 59 pruebas Android Host sin fallos y assembleDebug exitoso; sin instalación, sin prueba contra API ni recorrido físico. Backend y web no modificados: GERENTE no existe aún en el servidor y main del equipo concede todo a ADMIN; la propuesta de permisos debe acordarse con Roberto. En esta PC Gradle requiere JAVA_TOOL_OPTIONS=-Djdk.net.unixdomain.tmpdir=C:/gtmp (fallo «Unable to establish loopback connection» sin ese ajuste). Siguiente: acuerdo GERENTE con Roberto, versión 0.5.0, instalación -r y recorrido Almacén de llegada de guía en Samsung.

# Conexión USB de defensa — 24/11/2026

Tras reinicio, Samsung RFGL11XYCTD autorizado por USB. Hotspot no disponible: API anterior no podía publicar 192.168.137.1:8443. Se conserva detenida y se inicia indumotos-usb-defensa-api con la misma imagen 67e54f2, entorno, certificado, red y base, publicando únicamente 127.0.0.1:8092→8443. DB existente healthy; HTTPS validado 200. APK 0.4.4 compilado con -Pindumotos.backendUrl=https://127.0.0.1:8443, firma original comprobada e install -r Success. Túnel USB teléfono8443→PC8092. Artefacto y script de arranque en output/Indumotos-USB-2026-11-24 fuera del repositorio; APK público anterior intacto. La compilación detectó un separador junto a private set introducido por formato en OfflineSession; se retiró y compilación exitosa. Esto corrige la limitación de la comprobación por tokens del bloque anterior: no sustituye compilar. No se repitieron pruebas funcionales; login físico pendiente del usuario. No se modifica firewall ni se publica a la red de presentación.

# Revisión de estructura — 24/11/2026

Rama feature/ismael-catalogo-ventas, base 74940c9. Comparados los archivos versionados del aplicativo y la referencia PharmaMobile. Se aplicó su esquema KOTLIN_OFFICIAL a las 75 fuentes Kotlin, con separación de sentencias y .editorconfig. Lexer Kotlin: 79 fuentes y scripts comprobados con tokens/literales conservados respecto al respaldo previo (incluye la corrección de espacios de App.kt). git diff --check sin errores. No se recompiló, reinstaló ni repitieron pruebas funcionales por formato. APK vigente 0.4.4. Ver ESTRUCTURA-DEL-PROYECTO.md: App.kt y RemoteRepository aún concentran responsabilidades; las pantallas todavía no están agrupadas con sus ViewModels. Siguiente trabajo: extraer pantallas y organizar presentación en un cambio independiente, compilándolo y verificándolo. PharmaMobile se consultó sin modificarlo.

# Corte 24/11/2026 — perfil y navegación

**Cierre de defensa solicitado:**0.4.4/código17, código277bd46, suite64 aprobada y APK instalado. Ver ENTREGA-DEFENSA-20261124.md y build-044.json. Entregable público en entregables/android. Rama del backend publicada en feature/ismael-catalogo-ventas, código67e54f2; main del backend preservado por conflicto de versiones FlywayV32–V34 con el avance nuevo del equipo. Frontend se integra tal como está por orden expresa del responsable, declarando pendientes. Última validación física offline interrumpida por cambio de pantalla: no marcarla aprobada. Admin recibió por API únicamente FICHAS_REGISTRAR tras respaldar permisos y renovó perfil/descarga. No ampliar permisos ni afirmar colas offline generales. El resto de la página es antecedente.

Último corte:0.4.3/código16 instalada, source8223dff. Ver CAMARA-Y-PERFIL.md y build-043.json. Suite62 aprobada, misma firma y datos persistentes conservados. Fuente de fotos en diálogo Material3: tema oscuro revisado en Samsung; cámara real probada en0.4.2 con foto académica del monitor, retorno1/3 y temporal eliminado. Perfil por módulos plegados probado con Almacén. Formulario de0.4.3 observado con imagen1/3 sin registrar; no interrumpirlo ni actualizar otra vez sin considerar que esa selección no está guardada. Cancelación adicional de cámara/galería no completada: no declararla aprobada. Docker DBhealthy y APIHTTPS200 en hotspot privado, sin cambios de backend, firewall, migraciones ni registros históricos. El resto es antecedente.

Nuevo corte: 0.4.2-evolucion/código15 instalada, misma firma. Cámara del sistema o galería, hasta tres fotos acumulables de guía; perfil con módulos plegados basados en permisos efectivos. Ver CAMARA-Y-PERFIL.md. Build y suite62 aprobados. Docker DB existente healthy/API existente HTTPS200, sin cambios backend ni datos históricos. Samsung reconectado por ADB inalámbrico en hotspot. Falta captura física por el responsable, retorno a formulario y evidencia de imagen; no declarar ese recorrido aprobado todavía. El resto de esta página es antecedente.

Último resultado: consulta offline desbloqueada por el responsable, sesión cerrada y misma cuenta administrativa visible nuevamente en el selector. Defecto de desaparición corregido y comprobado en Samsung. Captura de Ajustes final revisada. Ver PERFIL-Y-NAVEGACION.md y build-041.json. La espera de desbloqueo descrita debajo ya se resolvió para esta comprobación; segundo desbloqueo de reentrada no ejecutado aún. No presentar como finalizadas las prácticas anteriores de fotos, pagos y reconexión.

Actualización del corte: ADB recuperado, 0.4.1 instalada (firma compatible, install-r Success). Build final aprobado; 59 pruebas móviles sin fallos/errores. Ver resultados físicos y límites en PERFIL-Y-NAVEGACION.md. Barra de conexión compactada, contraste oscuro ajustado; todas las acciones están en «Ver estado». Falta que el responsable complete el desbloqueo Android para comprobar el ciclo físico de cierre y reentrada offline. No pedir ni registrar su PIN. El párrafo siguiente describe el impedimento anterior, ya resuelto.

Rama feature/ismael-catalogo-ventas. Leer PERFIL-Y-NAVEGACION.md y EVOLUCION-ACTIVA.md. Correcciones de permanencia del perfil offline, pantallas de ajustes/perfil y Atrás por niveles. Suite móvil: 59 pruebas, cero fallos/errores. Versión0.4.1, código14; comprobar final del build en tmp/sprint2-auditoria/perfil-041-build.log. Samsung antes en192.168.137.64:45165 dejó de aceptar ADB: se solicitó nueva dirección principal, sin nuevo emparejamiento. No declarar instalada ni revisada físicamente esta versión hasta comprobarlo. Backend de este entorno: indumotos-evolucion-api, HTTPS192.168.137.1:8443, copiaDBV34; originalV23 conservado. No cambios backend para este bloque. Main intacto.

## Antecedentes

# Estado anterior — 0.3.5

Leer DEMOSTRACION.md. Appf9c24db, backend0e84511; 53 pruebas móviles,8 backend y14 HTTP aprobadas. Recuperación mediante administrador, tokens anteriores invalidados y navegación de Traslados corregida. APK instalado sin borrado. Inventario: corrección del salto de carga, revisión perceptiva pendiente. Solo iniciar DB y API actuales; detalles/puertos/script en DEMOSTRACION.md. Main intacto.

## Antecedentes

# Estado vigente — login0.3.4

Código adff08e, rama feature/ismael-offline-cuentas. Leer LOGIN-034.md y PENDIENTES-ENTREGA.md. Login limpio con botón Sin conexión y selector de cuentas; tres comprobaciones Samsung y build aprobados, instalación compatible sin borrado. Suite53 anterior conservada, no repetida. Backend/BD no cambiaron en este bloque. Main intacto.

## Antecedentes

# Estado vigente — cuentas y perfiles0.3.3

Leer CUENTAS-Y-PERFILES-20261123.md. App feature/ismael-offline-cuentas (código14618b2); backend feature/ismael-cuentas-presentacion (sin cambios Java). 53 pruebas aprobadas y seis logins HTTP200. Samsung conserva cuatro perfiles descargados tras reapertura. Credenciales académicas configuradas localmente, sin publicarlas. Catálogo/sedes/guías sintéticos renombrados con respaldo e IDs conservados. Facturación habilitada solo para consulta por aprobación explícita: dos lecturas200 y cinco escrituras403 verificadas. Main intacto.

## Antecedentes

# Estado vigente — offline 0.3.2

Leer OFFLINE-CONTINUIDAD.md y OFFLINE-USO.md. APK código92f3bce, backend95261ad; 51 pruebas móviles,2 backend,14 HTTP aprobadas. Samsung conservó el borrador después de actualización/reapertura y lo sincronizó: API confirma mismo motor, un borrador y stock0. Evidencias y manifiesto en docs. Main intacto. Falta validación integral Sprint2/release/iOS; no confundir las notas históricas siguientes con estado vigente.

## Antecedentes cronológicos

# Continuidad — 23/11/2026

BLOQUE ACTIVO OFFLINE: ver OFFLINE-CONTINUIDAD.md. Usuario autorizó continuar con consulta local y conservación/sincronización segura de borradores, guardando avances por reinicios/RAM. Base be14bcf; arquitectura y alcance registrados antes de implementar. No confundir las pruebas anteriores con validación offline.

ESTADO MÁS RECIENTE: leer CIERRE-PARIDAD-20261123.md. Implementados usuarios/listado/búsqueda/paginación, acceso por nombre, permisos dinámicos, fichas vinculadas y datos de guía en ficha, búsqueda automática/páginas de inventario. Código 824be6c + f24119d. APK 0.2.4/código 6. API completa: 110 comprobaciones aprobadas; Docker API con Tesseract español, puerto loopback8090, copia V23. QA de roles aisladas y secretos privados. Samsung verificó cuentas/accesos/guías/ficha/copia/logout; recepción en teléfono quedó sin envío acreditado al fallar ADB y solicitar el usuario publicar ya. APK/manifiesto final build-cierre-20261123.json. No declarar los ocho recorridos físicos aprobados ni iOS. Las notas anteriores de faltantes y Tesseract ausente quedan superadas por este estado.

Cotejo solicitado por el usuario después de 0.2.3: PARIDAD-WEB-SPRINT2.md ahora diferencia implementado, faltante y no verificado. Faltantes reales: listado/búsqueda/paginación de usuarios; selección de cuenta por nombre en accesos en lugar de ID; catálogo de permisos de UI incompleto (solo seis antiguos); fichas vinculadas en detalle de llegada ausentes en nueva pantalla. No declarar paridad completa. Priorizar esos cambios antes de pruebas integrales por rol. Referencias remotas main comprobadas sin cambios (web f2981a3/backend 5b37b9b). Este bloque solo inspecciona/documenta, no modifica aplicación/BD ni recompila.

Validación física posterior 18:32 Lima: usuario ingresó con ADMIN. Nueve comprobaciones 0.2.3 de selectores y Atrás aprobadas; capturas revisadas e informe en docs/evidencias/paridad-20261123. Se comprobó regreso a Inicio, cierre del menú tras animación, aviso y salida por doble pulsación. App reabierta en login. Sin guardar combinaciones. Horizontal/texto ampliado/confirmaciones de descarte y recorridos por otros roles pendientes. Ver REVISION-UX-PARIDAD-20261123.md para alcance e intento prematuro de cierre del menú.

Incremento posterior dcf0a10, 0.2.3/código 5: Catálogo adaptable con desplegables Material/formulario plegable, Atrás→Inicio y doble pulsación para salir; protección al descartar cambios de guía/catálogo. Compilación final BUILD SUCCESSFUL, firma compatible verificada e instalación -r Success en Samsung. Hash y ruta en build-responsive-20261123.json. Ver REVISION-UX-PARIDAD-20261123.md. Usuario confirmó selectores 0.2.2; diseño/gestos 0.2.3 aún pendientes de login manual. Salud HTTP 200 y cuatro rechazos sin token HTTP 401 comprobados en verificacion-http-20261123.json. Sin escrituras de datos por esas comprobaciones. Solo ADMIN existente: validación funcional por rol sigue pendiente, igual OCR sin Tesseract.

Corrección posterior solicitada por el usuario: confirmó que Catálogo muestra marcas/modelos/colores desde el Samsung. Eso acredita la consulta de catálogo desde la app, sin cerrar los demás recorridos. El formulario administrativo ahora ofrece selección existente y «Añadir» para escribir un valor nuevo, con dependencia marca→modelo→color y limpieza de selecciones descendientes. Código 70ac04c, versión 0.2.2/código 4. Compilación aprobada y apksigner verificado con la misma firma; install -r Success y versión 0.2.2 comprobada en Samsung. Hash/ruta en build-catalogo-20261123.json. Sin cambios backend/BD. Validación manual de estos selectores pendiente; no se repitieron suites anteriores por esta corrección de interfaz.

Actualización de entorno: ver ENTORNO-PARIDAD-20261123.md. Respaldo V15 restaurado y copia aislada migrada V23; original permanece V15. Backend HTTP 200 en 127.0.0.1:8090. Samsung autorizado, APK 0.2.1 actualizado con firma compatible y túnel 8089→8090. Login manual pendiente; solo cuenta ADMIN existente, OCR sin Tesseract disponible. Esto actualiza la preparación descrita más abajo, sin acreditar los recorridos funcionales.

Repositorio móvil: 07Ismael02/InduMotos_AS. Directorio de trabajo: C:/Users/Ismael Logacho/Documents/PharmaMobil/proyecto-final-dam/InduMotos-Sprint2. Rama: feature/sprint2-paridad-web, desde 42445cb. Main no se modifica.

Se contrastaron main web f2981a3 y main backend 5b37b9b. Las copias Referencia-Web-Sprint2 y Referencia-Backend-Sprint2 son fuentes de lectura, no reemplazan los repositorios del equipo. El backend correcto sigue siendo Akatosh4019/BACK-END-INDUMOTOS; no backend-DAM-final.

Commits de implementación: d9cedb2 (catálogo/solicitudes), 2f06eff (fotos, borradores, OCR, finalización y edición). Seguidos por 0db7fbd (revisión OCR/recarga) y 58972fe (navegación sin consulta antigua). APK 0.2.1-sprint2, código 3, firmado con la misma clave Debug; 23 pruebas aprobadas. Hash y artefacto estable en build-paridad-20261123.json; no inferir que el servidor o el teléfono se probaron por haber compilado.

El backend nuevo usa V23; el entorno previo usaba indumotos_s2_verificacion en V15. No aplicar cambios sobre esa base de manera implícita. Preparar una copia aislada y revisar respaldo antes de la integración física. No se han creado usuarios ni cambiado contraseñas/permisos en este bloque.

Arquitectura y funciones: ver README y PARIDAD-WEB-SPRINT2.md. Domain contiene contratos/modelos; data contiene GuideRemoteRepository y RemoteRepository; presentation contiene GuidesViewModel/CatalogViewModel/OperationsViewModel; las pantallas nuevas son archivos separados. Koin proporciona las interfaces. Android usa selector de documentos y adapta imágenes; no solicita lectura general del almacenamiento.

Siguiente validación: matriz PRUEBAS-PARIDAD-SPRINT2.md con backend actualizado y cuentas operativas autorizadas. Conservar datos y clave, verificar apksigner antes de instalar. Registrar evidencias reales del nuevo build, no reutilizar capturas antiguas como nuevas. Web y Figma pertenecen a otros colaboradores; la aceptación de la regla HU-27 permanece pendiente.

Los resultados históricos del 19/11 y el Excel no certifican este incremento. Solo actualizar SCRUM S2 19-11-2026 con fecha real de actividad, sin enlaces ni cambios de formato. No agregar pestañas.
