package pe.indumotos.mobile.presentation.guides

import pe.indumotos.mobile.*
import pe.indumotos.mobile.ui.*
import pe.indumotos.mobile.presentation.inventory.*

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import org.koin.compose.viewmodel.koinViewModel
import pe.indumotos.mobile.domain.*
import kotlinx.serialization.json.*

@Composable
fun GuidesScreen(
    account: Access,
    editing: Boolean,
    pickPhotos: ((PhotoSelection) -> Unit) -> Unit,
    expired: () -> Unit,
    offlineStatus: OfflineStatus = OfflineStatus()
) {
    val vm: GuidesViewModel = koinViewModel();

    val s by vm.state.collectAsState()
    fun can(code: String) = account.permisos.any { it.codigo == code && it.permitido }
    val canEdit = account.canRegisterGuideDrafts()
    var query by remember { mutableStateOf("") };

    var creating by remember { mutableStateOf(false) }
    var warehouse by remember { mutableStateOf<Site?>(null) }
    var confirmReload by remember { mutableStateOf(false) };

    var confirmFinish by remember { mutableStateOf(false) };

    var confirmLeave by remember { mutableStateOf(false) }
    var page by remember(s.selected?.id) { mutableStateOf(0) };

    var zoom by remember { mutableStateOf(false) }
    var viewedFicha by remember(s.selected?.id) { mutableStateOf<JsonObject?>(null) }
    var resolve by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }
    fun hasUnsaved() = s.drafts.any { d ->
        listOf(
            d.marca,
            d.modelo,
            d.color,
            d.chasisCompleto,
            d.numeroMotor,
            d.dua,
            d.itemDua
        ).any { it.isNotBlank() } && s.registration?.borradores?.none { it == d } != false && s.local.none { it.draft == d }
    }
    LaunchedEffect(
        offlineStatus.syncing,
        s.selected?.id
    ) { if (!offlineStatus.syncing) vm.refreshLocalState() }
    var leaveHome by remember { mutableStateOf(false) }
    val returnHome = LocalReturnHome.current
    LocalSystemBack.current(true) {
        if (!s.busy) {
            when {
                viewedFicha != null -> viewedFicha = null
                zoom -> zoom = false
                creating -> creating = false
                s.selected != null -> {
                    leaveHome = false;
                    if (hasUnsaved()) confirmLeave = true else vm.list(
                        s.query,
                        s.filter
                    )
                }

                else -> returnHome()
            }
        }
    }
    DisposableEffect(account.usuarioId, editing) { onDispose { vm.reset() } }
    LaunchedEffect(
        account.usuarioId,
        editing
    ) {
        vm.reset();
        // Fichas trabaja sobre guías pendientes; Llegadas muestra todas, igual que la web.
        if (can("INVENTARIO_CONSULTAR")) vm.list(filter = if (editing) "PENDIENTE" else "")
    }
    LaunchedEffect(s.expired) { if (s.expired) expired() }
    LaunchedEffect(s.selected?.id) { if (s.selected != null) creating = false }
    fun leave() {
        leaveHome = false;
        if (hasUnsaved()) confirmLeave = true else vm.list(s.query, s.filter)
    }
    BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
        val compactPhoto = maxHeight < 500.dp
        Column(Modifier.fillMaxSize()) {
            if (s.selected != null) OutlinedButton(
                onClick = { leave() },
                enabled = !s.busy,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) { Text("← Volver a guías") }
            if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            // Con la ventana de nueva llegada abierta, el aviso se muestra dentro de ella.
            s.error?.takeUnless { creating }?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp)
                )
            }
            s.message?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(16.dp)
                )
            }
            val arrival = s.selected
            if (arrival == null) LazyColumn(
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        if (editing) "Registrar motocicletas de una guía" else "Recepción de guías",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        when {
                            editing -> "Selecciona una guía pendiente. Guarda cada moto como borrador antes de finalizar el registro."
                            can("LLEGADAS_REGISTRAR") -> "Registra la guía recibida y adjunta sus fotos."
                            else -> "Consulta de guías recibidas. El registro de una llegada nueva lo realiza Almacén."
                        }
                    )
                    if (!editing && can("LLEGADAS_REGISTRAR")) {
                        if (offlineStatus.offline) Text("Para registrar una llegada nueva con fotos necesitas conexión al servidor.")
                        else Button(
                            onClick = { creating = true },
                            enabled = !s.busy
                        ) { Text("Nueva llegada con fotos") }
                    }
                    if (can("INVENTARIO_CONSULTAR")) {
                        OutlinedTextField(
                            query,
                            { query = it },
                            label = { Text("Número de guía") },
                            singleLine = true,
                            enabled = !s.busy,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ArrivalText.filters.forEach { (value, label) ->
                                FilterChip(
                                    selected = s.filter == value,
                                    onClick = { vm.list(query, value) },
                                    enabled = !s.busy,
                                    label = { Text(label) })
                            }
                        }
                        s.page?.let { Text("${it.totalElementos} guías", style = MaterialTheme.typography.labelMedium) }
                        OutlinedButton(
                            onClick = { vm.list(query, s.filter) },
                            enabled = !s.busy
                        ) { Text("Buscar / actualizar") }
                    } else Text("Tu cuenta puede registrar la recepción; la consulta requiere permiso de inventario.")
                }
                items(s.page?.items.orEmpty(), key = { it.id }) { row ->
                    OutlinedCard(
                        onClick = { vm.select(row, canEdit) },
                        enabled = !s.busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "Guía ${row.numeroGuia}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                ArrivalText.state(row.estadoRegistro),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (row.estadoRegistro == "CONFIRMADA") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                            )
                            Text(ArrivalText.quantities(row))
                            Text("${limaTimestamp(row.fechaLlegada)} · Registró: ${row.receptorUsuario}")
                            row.observacion?.takeIf { it.isNotBlank() }?.let {
                                Text("Observación: $it", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(if (canEdit && row.estadoRegistro == "PENDIENTE") "Continuar registro →" else "Consultar guía →")
                        }
                    }
                }
                if (!s.busy && s.page?.items?.isEmpty() == true) item { Text("No hay guías que coincidan con esta consulta.") }
                s.page?.let { result ->
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = {
                                vm.list(
                                    s.query,
                                    s.filter,
                                    result.pagina - 1
                                )
                            }, enabled = !s.busy && result.pagina > 0) { Text("Anterior") }
                            Text(
                                "${result.pagina + 1} / ${result.totalPaginas.coerceAtLeast(1)}",
                                Modifier.padding(top = 14.dp)
                            )
                            OutlinedButton(onClick = {
                                vm.list(
                                    s.query,
                                    s.filter,
                                    result.pagina + 1
                                )
                            }, enabled = !s.busy && result.pagina + 1 < result.totalPaginas) {
                                Text(
                                    "Siguiente"
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    "Guía ${arrival.numeroGuia}",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Text(
                    ArrivalText.state(arrival.estadoRegistro) + " · " + ArrivalText.quantities(arrival),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Text(
                    "${limaTimestamp(arrival.fechaLlegada)} · Registró: ${arrival.receptorUsuario}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                ArrivalText.difference(arrival)?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp))
                }
                arrival.observacion?.takeIf { it.isNotBlank() }?.let {
                    Text("Observación: $it", style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp))
                }
                s.detail?.confirmadoPor?.let { quien ->
                    Text(
                        "Confirmada por $quien" + (s.detail?.confirmadoEn?.let { " · " + limaTimestamp(it) } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                val registration = s.registration
                if (s.imageBytes != null && compactPhoto) TextButton(onClick = {
                    zoom = true
                }) { Text("Ver foto de la guía") }
                if (s.imageBytes != null && !compactPhoto) {
                    GuidePicture(
                        requireNotNull(s.imageBytes),
                        Modifier.fillMaxWidth().height(170.dp)
                    )
                    Row(
                        Modifier.padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { vm.image(s.imageIndex - 1) },
                            enabled = !s.busy && s.imageIndex > 0
                        ) { Text("‹") }
                        Text(
                            "Foto ${s.imageIndex + 1} de ${s.images.size}",
                            Modifier.padding(top = 14.dp)
                        )
                        OutlinedButton(
                            onClick = { vm.image(s.imageIndex + 1) },
                            enabled = !s.busy && s.imageIndex + 1 < s.images.size
                        ) { Text("›") }
                        TextButton(onClick = { zoom = true }) { Text("Ampliar") }
                    }
                }
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        if (registration != null && can("INVENTARIO_CONSULTAR")) OutlinedButton(
                            onClick = {
                                if (hasUnsaved()) confirmReload = true else vm.select(
                                    arrival,
                                    canEdit
                                )
                            },
                            enabled = !s.busy
                        ) { Text(if (offlineStatus.offline) "Recargar datos locales" else "Actualizar desde servidor") }
                        if (canEdit && offlineStatus.offline && registration != null && !registration.terminado) Text(
                            "Puedes completar y guardar borradores en este teléfono. Inicia sesión online para sincronizarlos; la finalización requiere conexión.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        registration?.let { Text("Registradas: ${it.registradas} · Pendientes: ${it.pending} · ${if (it.terminado) "Confirmada" else "Pendiente"}") }
                        if (s.images.isEmpty() && !s.busy) Text("Esta recepción no tiene fotos adjuntas.")
                        if (registration == null && !s.busy && can("INVENTARIO_CONSULTAR")) OutlinedButton(
                            onClick = {
                                vm.select(
                                    arrival,
                                    canEdit
                                )
                            }) { Text("Cargar detalle de guía") }
                        if (canEdit && registration != null && !registration.terminado) OutlinedButton(
                            onClick = vm::ocr,
                            enabled = !s.busy && !offlineStatus.offline && s.images.isNotEmpty()
                        ) { Text("Leer fotos con OCR") }
                    }
                    items(
                        s.local.filter { it.state in listOf("CONFLICT", "DENIED") },
                        key = { "local-${it.draft.posicion}" }) { local ->
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    DraftStatusText.cardTitle(local.draft.posicion, local.state, local.detail),
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(local.detail ?: "Revisa los cambios antes de enviar.")
                                Text("En el teléfono: " + DraftStatusText.summary(local.draft), style = MaterialTheme.typography.bodySmall)
                                registration?.borradores?.firstOrNull { it.posicion == local.draft.posicion }?.let { server ->
                                    Text("En el servidor: " + DraftStatusText.summary(server), style = MaterialTheme.typography.bodySmall)
                                    DraftStatusText.differences(local.draft, server).takeIf { it.isNotEmpty() }?.let {
                                        Text("Cambia: " + it.joinToString(", "), style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                                if (registration?.terminado != true) OutlinedButton(
                                    onClick = {
                                        resolve = local.draft.posicion to true
                                    },
                                    enabled = !s.busy && !offlineStatus.offline
                                ) { Text("Enviar mis datos") }
                                TextButton(
                                    onClick = { resolve = local.draft.posicion to false },
                                    enabled = !s.busy
                                ) { Text("Usar los datos del servidor") }
                            }
                        }
                    }
                    s.detail?.let { detail ->
                        item {
                            Text(
                                "Fichas vinculadas · ${detail.cantidadFichas}",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        items(detail.fichas, key = { "ficha-" + it["id"]!!.jsonPrimitive.long }) { ficha ->
                            OutlinedCard(onClick = {
                                viewedFicha =
                                    JsonObject(ficha + ("llegada" to Json.encodeToJsonElement(detail.llegada)))
                            }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp)) {
                                    Text("${ficha["marca"]?.jsonPrimitive?.content.orEmpty()} ${ficha["modelo"]?.jsonPrimitive?.content.orEmpty()}")
                                    Text(
                                        ficha["chasisCompleto"]?.jsonPrimitive?.content
                                            ?: ficha["chasisVista"]?.jsonPrimitive?.content.orEmpty()
                                    )
                                    Text("Abrir ficha y copiar chasis →")
                                }
                            }
                        }
                        if (detail.fichas.isEmpty()) item { Text("Esta guía todavía no tiene motocicletas incorporadas al inventario.") }
                    }
                    if (canEdit && registration != null && !registration.terminado) {
                        s.ocr?.let { result ->
                            item {
                                Text("${result.fotosAnalizadas} fotos analizadas; ${result.sugerencias.size} sugerencias. Comprueba cada carácter antes de guardar.")
                                Row {
                                    Checkbox(
                                        s.ocrReviewed,
                                        vm::reviewed,
                                        enabled = !s.busy
                                    );
                                    Text("Revisé los datos contra las fotos")
                                }
                            }
                        }
                        items(s.drafts.drop(page * 5).take(5), key = { "borrador-${it.posicion}" }) { draft ->
                            val local = s.local.firstOrNull { it.draft.posicion == draft.posicion }
                            val saved = registration.borradores.any { it == draft } && local == null
                            DraftEditor(draft, s.options, s.busy, vm::edit)
                            Text(
                                DraftStatusText.block(saved, local?.state, local?.draft == draft, DraftStatusText.isEmpty(draft), local?.detail),
                                color = when {
                                    saved -> MaterialTheme.colorScheme.secondary
                                    local == null && DraftStatusText.isEmpty(draft) -> MaterialTheme.colorScheme.onSurfaceVariant
                                    else -> MaterialTheme.colorScheme.error
                                }
                            )
                            s.ocr?.sugerencias?.getOrNull(draft.posicion - 1)?.let { suggestion ->
                                Text("OCR: ${suggestion.marca} ${suggestion.modelo} · ${suggestion.color} · ${suggestion.chasisCompleto}")
                                if (registration.borradores.none { it.posicion == draft.posicion }) TextButton(
                                    onClick = {
                                        vm.useSuggestion(
                                            draft.posicion - 1,
                                            draft.posicion
                                        )
                                    },
                                    enabled = !s.busy
                                ) { Text("Usar sugerencia y revisar") }
                            }
                            Button(
                                onClick = { vm.save(draft) },
                                enabled = !s.busy && !saved && s.ocrReviewed && !(local?.draft == draft && local.state == "PENDING")
                            ) { Text("Guardar borrador ${draft.posicion}") }
                            HorizontalDivider()
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { page-- },
                                    enabled = !s.busy && page > 0
                                ) { Text("5 anteriores") }
                                OutlinedButton(
                                    onClick = { page++ },
                                    enabled = !s.busy && (page + 1) * 5 < s.drafts.size
                                ) { Text("5 siguientes") }
                            }
                            Button(
                                onClick = {
                                    warehouse = null;
                                    confirmFinish = true;
                                    vm.warehouses()
                                },
                                enabled = !s.busy && !offlineStatus.offline && s.local.isEmpty() && s.ocrReviewed && GuideRules.canFinish(
                                    registration,
                                    s.drafts
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Finalizar registro de la guía") }
                            Text("Solo finalizar incorpora las fichas al inventario. No registres motos que no llegaron físicamente.")
                        }
                    } else if (registration?.terminado == true) item { Text("Registro confirmado. Esta guía está en modo consulta.") }
                    else if (!editing) item { Text("Para registrar las motocicletas, Inventarios debe abrir Fichas y seleccionar esta guía.") }
                }
            }
        }
    }
    viewedFicha?.let { ficha -> MotorcycleDetail(ficha, s.busy, { viewedFicha = null }) {} }
    resolve?.let { (position, keep) ->
        AlertDialog(
            onDismissRequest = { resolve = null },
            title = { Text(if (keep) "Enviar mis datos" else "Usar los datos del servidor") },
            text = { Text(if (keep) "Tus datos del teléfono reemplazarán los del servidor para la moto $position, solo si nadie más la cambió mientras tanto. Si vuelve a cambiar, se te avisará otra vez." else "Se borrará la copia del teléfono de la moto $position y quedarán los datos del servidor. El servidor no se modifica.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        resolve = null;
                        vm.resolveLocal(position, keep)
                    },
                    enabled = !s.busy
                ) { Text("Confirmar") }
            },
            dismissButton = { TextButton(onClick = { resolve = null }) { Text("Cancelar") } })
    }
    if (creating) NewArrivalDialog(s.busy, s.error, pickPhotos, { creating = false }, vm::register)
    if (zoom && s.imageBytes != null) ZoomGuide(requireNotNull(s.imageBytes)) { zoom = false }
    if (confirmReload) AlertDialog(
        onDismissRequest = { confirmReload = false },
        title = { Text("Recargar registro") },
        text = { Text("Se conservarán los borradores del servidor y se descartarán los cambios locales sin guardar.") },
        confirmButton = {
            TextButton(onClick = {
                confirmReload = false;
                s.selected?.let {
                    vm.select(
                        it,
                        canEdit
                    )
                }
            }) { Text("Recargar") }
        },
        dismissButton = { TextButton(onClick = { confirmReload = false }) { Text("Cancelar") } })
    if (confirmFinish) AlertDialog(
        onDismissRequest = { if (!s.busy) confirmFinish = false },
        title = { Text("Finalizar registro") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Selecciona el almacén que recibió la guía. Se incorporarán las motos y se guardará su ubicación inicial.")
                SimpleChoice(
                    "Almacén",
                    warehouse?.let { "${it.codigo} · ${it.nombre}" }.orEmpty(),
                    s.warehouses.map { "${it.codigo} · ${it.nombre}" },
                    !s.busy
                ) { value ->
                    warehouse = s.warehouses.firstOrNull { "${it.codigo} · ${it.nombre}" == value }
                }
                s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    confirmFinish = false;
                    vm.finish(warehouse!!.id)
                },
                enabled = !s.busy && warehouse != null
            ) { Text("Finalizar") }
        },
        dismissButton = {
            TextButton(onClick = { confirmFinish = false }, enabled = !s.busy) {
                Text("Cancelar")
            }
        })
    if (confirmLeave) AlertDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text("Cambios sin guardar") },
        text = { Text("Hay bloques editados que aún no están guardados en el servidor. ¿Deseas salir y descartar esos cambios locales?") },
        confirmButton = {
            TextButton(onClick = {
                confirmLeave = false;
                if (leaveHome) returnHome() else vm.list(s.query, s.filter)
            }) { Text("Descartar y volver") }
        },
        dismissButton = {
            TextButton(onClick = {
                confirmLeave = false
            }) { Text("Seguir editando") }
        })
}

@Composable
internal fun ChoiceField(
    label: String,
    value: String,
    options: List<String>,
    enabled: Boolean,
    change: (String) -> Unit
) {
    var expanded by remember(options) { mutableStateOf(false) }
    Box {
        OutlinedCard(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium
                );
                Text(value.ifBlank { "Seleccionar" })
            }
        }
        DropdownMenu(
            expanded && enabled,
            { expanded = false },
            modifier = Modifier.heightIn(max = 280.dp)
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        change(option);
                        expanded = false
                    })
            }
            if (options.isEmpty()) DropdownMenuItem(
                text = { Text("Sin opciones disponibles") },
                onClick = {},
                enabled = false
            )
        }
    }
}

@Composable
internal fun DraftEditor(
    d: MotorcycleDraft,
    options: List<CatalogOption>,
    busy: Boolean,
    edit: (MotorcycleDraft) -> Unit
) {
    Text("Motocicleta ${d.posicion}", style = MaterialTheme.typography.titleMedium)
    ChoiceField("Marca", d.marca, options.brands(), !busy) {
        edit(
            d.copy(
                marca = it,
                modelo = "",
                color = ""
            )
        )
    }
    ChoiceField(
        "Modelo",
        d.modelo,
        options.models(d.marca),
        !busy && d.marca.isNotBlank()
    ) { edit(d.copy(modelo = it, color = "")) }
    ChoiceField(
        "Color",
        d.color,
        options.colors(d.marca, d.modelo),
        !busy && d.modelo.isNotBlank()
    ) { edit(d.copy(color = it)) }
    OutlinedTextField(
        d.chasisCompleto,
        { if (it.length <= 120) edit(d.copy(chasisCompleto = it)) },
        label = { Text("Chasis completo") },
        enabled = !busy,
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        d.numeroMotor,
        { if (it.length <= 120) edit(d.copy(numeroMotor = it)) },
        label = { Text("Número de motor") },
        enabled = !busy,
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        d.dua,
        { if (it.length <= 120) edit(d.copy(dua = it)) },
        label = { Text("DUA") },
        enabled = !busy,
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        d.itemDua,
        { if (it.length <= 120) edit(d.copy(itemDua = it)) },
        label = { Text("Ítem DUA") },
        enabled = !busy,
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun NewArrivalDialog(
    busy: Boolean,
    error: String?,
    pick: ((PhotoSelection) -> Unit) -> Unit,
    close: () -> Unit,
    submit: (String, Int, Int, String, List<GuidePhoto>) -> Unit
) {
    var guide by remember { mutableStateOf("") };

    var declared by remember { mutableStateOf("") };

    var received by remember { mutableStateOf("") };

    var note by remember { mutableStateOf("") }
    var photos by remember { mutableStateOf<List<GuidePhoto>>(emptyList()) };

    var local by remember { mutableStateOf<String?>(null) }
    var guideError by remember { mutableStateOf<String?>(null) }
    // Si el servidor rechaza la guía por repetida, el aviso se muestra en su propio campo.
    LaunchedEffect(error) { if (error?.contains("ya está registrada") == true) guideError = error }
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text("Nueva llegada") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Los avisos van arriba: al pie quedaban ocultos por las fotos y el teclado.
                (local ?: error?.takeUnless { it.contains("ya está registrada") })?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
                OutlinedTextField(
                    guide,
                    {
                        guide = GuideRules.guideNumberTyping(it);
                        guideError = null
                    },
                    label = { Text("Guía de remisión (serie-número)") },
                    placeholder = { Text("T001-00012345") },
                    isError = guideError != null,
                    supportingText = { Text(guideError ?: "Serie de 4 caracteres, guion y número, como figura en la guía.") },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters)
                )
                OutlinedTextField(
                    declared,
                    { declared = it },
                    label = { Text("Cantidad declarada") },
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                OutlinedTextField(
                    received,
                    { received = it },
                    label = { Text("Cantidad recibida") },
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                OutlinedTextField(
                    note,
                    { if (it.length <= 1000) note = it },
                    label = { Text("Observación opcional") },
                    enabled = !busy
                )
                OutlinedButton(
                    onClick = {
                        pick { result ->
                            local =
                                result.error;
                            if (result.error == null && result.photos.isNotEmpty()) runCatching {
                                GuideRules.addPhotos(
                                    photos,
                                    result.photos
                                )
                            }.onSuccess { photos = it }.onFailure { local = it.message }
                        }
                    },
                    enabled = !busy && photos.size < 3
                ) { Text("Añadir foto de la guía (${photos.size}/3)") }
                Text("JPG/PNG · hasta 5 MB por foto · mínimo 600 × 600 px · máximo 20 MP.")
                photos.forEachIndexed { i, photo ->
                    GuidePicture(
                        photo.bytes,
                        Modifier.fillMaxWidth().height(110.dp)
                    );
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(
                            "Foto ${i + 1}",
                            Modifier.weight(1f)
                        );
                        TextButton(onClick = {
                            photos = photos.filterIndexed { index, _ -> index != i }
                        }, enabled = !busy) { Text("Quitar") }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                guideError = runCatching { GuideRules.guideNumber(guide) }.exceptionOrNull()?.message
                local = if (guideError != null) null else runCatching {
                    GuideRules.arrival(
                        guide,
                        declared.toIntOrNull() ?: 0,
                        received.toIntOrNull() ?: 0,
                        photos
                    )
                }.exceptionOrNull()?.message
                if (guideError == null && local == null) submit(guide, declared.toInt(), received.toInt(), note, photos)
            }, enabled = !busy) { Text("Registrar llegada") }
        },
        dismissButton = { TextButton(onClick = close, enabled = !busy) { Text("Cancelar") } })
}

@Composable
private fun GuidePicture(bytes: ByteArray, modifier: Modifier) {
    val bitmap = remember(bytes) { decodeGuideImage(bytes) }
    if (bitmap != null) Image(
        bitmap,
        "Foto de la guía para revisión",
        modifier
    ) else Text("No se pudo mostrar esta imagen.")
}

@Composable
private fun ZoomGuide(bytes: ByteArray, close: () -> Unit) {
    var scale by remember { mutableStateOf(1f) };

    var x by remember { mutableStateOf(0f) };

    var y by remember { mutableStateOf(0f) }
    val transform = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 6f);
        x += pan.x;
        y += pan.y
    }
    Dialog(onDismissRequest = close) {
        Surface {
            Column {
                Text("Amplía con dos dedos y arrastra para revisar.", Modifier.padding(12.dp))
                Box(Modifier.fillMaxWidth().height(420.dp).transformable(transform)) {
                    GuidePicture(
                        bytes,
                        Modifier.fillMaxSize().graphicsLayer {
                            scaleX = scale;
                            scaleY = scale;
                            translationX = x;
                            translationY = y
                        })
                }
                TextButton(onClick = close) { Text("Volver al registro") }
            }
        }
    }
}
