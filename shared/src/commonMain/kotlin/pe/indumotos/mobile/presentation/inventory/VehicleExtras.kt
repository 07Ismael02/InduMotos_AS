package pe.indumotos.mobile.presentation.inventory

import pe.indumotos.mobile.*
import pe.indumotos.mobile.ui.*

import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import kotlinx.serialization.json.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.koin.compose.viewmodel.koinViewModel
import pe.indumotos.mobile.domain.*

/*
 * Secciones de la ficha que dependen de la unidad (disponibilidad, características, fotografías y recorrido).
 * Comparten un solo VehicleViewModel; cada aviso se muestra dentro de la sección donde ocurrió.
 */

private fun Access.can(code: String) = permisos.any { it.codigo == code && it.permitido }

/** Crea el ViewModel de la ficha y carga sus datos una vez por moto y cuenta. */
@Composable
internal fun rememberVehicle(id: Long, account: Access, expired: () -> Unit): VehicleViewModel {
    val vm: VehicleViewModel = koinViewModel(key = "ficha-$id-${account.usuarioId}")
    val s by vm.state.collectAsState()
    DisposableEffect(id, account.usuarioId) { onDispose { vm.reset() } }
    LaunchedEffect(id, account.usuarioId) { vm.load(id, account.can("DISPONIBILIDAD_CONSULTAR")) }
    LaunchedEffect(s.expired) { if (s.expired) expired() }
    return vm
}

@Composable
private fun AreaNotice(s: VehicleUi, area: VehicleArea) {
    s.errors[area]?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
    s.messages[area]?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium) }
}

/** Dos datos en la misma fila para que la ficha sea más compacta. */
@Composable
private fun ValuePair(leftLabel: String, left: String?, rightLabel: String, right: String?) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f)) { DetailValue(leftLabel, left) }
        Box(Modifier.weight(1f)) { DetailValue(rightLabel, right) }
    }
}

// ---------------------------------------------------------------- Disponibilidad

@Composable
internal fun VehicleStatusSection(vm: VehicleViewModel, account: Access, offline: Boolean) {
    if (!account.can("DISPONIBILIDAD_CONSULTAR")) return
    val s by vm.state.collectAsState()
    var change by remember { mutableStateOf<String?>(null) }
    var reason by remember { mutableStateOf("") }
    DetailGroup("Disponibilidad") {
        AreaNotice(s, VehicleArea.STATUS)
        val a = s.availability
        if (a == null) {
            if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (s.errors[VehicleArea.STATUS] == null) Text("Consultando estado…", style = MaterialTheme.typography.bodySmall)
        } else {
            Text(vehicleStateLabel(a.estado), style = MaterialTheme.typography.titleMedium)
            Text(a.motivo, style = MaterialTheme.typography.bodyMedium)
            Text(
                if (a.puedeOfrecerse) "Disponible para ofrecer" else "No disponible para venta",
                style = MaterialTheme.typography.labelLarge,
                color = if (a.puedeOfrecerse) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
            ValuePair("Ubicación", a.ubicacion, "Último cambio", a.actualizadoEn?.let(::limaTimestamp))
            if (!offline && account.can("DISPONIBILIDAD_CAMBIAR") && a.estado !in listOf("VENDIDA", "EN_TRANSITO"))
                OutlinedButton(
                    onClick = { reason = ""; change = if (a.estado == "BLOQUEADA") "HABILITADA" else "BLOQUEADA" },
                    enabled = !s.busy
                ) { Text(if (a.estado == "BLOQUEADA") "Reactivar motocicleta" else "Desactivar motocicleta") }
        }
    }
    change?.let { target ->
        AlertDialog(
            onDismissRequest = { change = null },
            title = { Text(if (target == "HABILITADA") "Reactivar motocicleta" else "Desactivar motocicleta") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Se conservarán la ficha y su historial. Indica el motivo.")
                    OutlinedTextField(
                        reason,
                        { if (it.length <= 500) reason = it },
                        label = { Text("Motivo") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = { change = null; vm.change(target, reason) }, enabled = reason.isNotBlank() && !s.busy) {
                    Text("Confirmar")
                }
            },
            dismissButton = { TextButton(onClick = { change = null }) { Text("Cancelar") } })
    }
}

// ---------------------------------------------------------------- Características (ficha ampliada)

private fun catalogSummary(model: CatalogReference): String? = listOfNotNull(
    when { model.electric -> "Eléctrica"; model.combustion -> "Combustión"; else -> null },
    model.cilindrada?.let { "$it cc" },
    model.transmision
).joinToString(" · ").ifBlank { null }

@Composable
internal fun VehicleSpecsSection(vm: VehicleViewModel, account: Access, offline: Boolean) {
    val s by vm.state.collectAsState()
    var edit by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    DetailGroup("Características") {
        AreaNotice(s, VehicleArea.SPECS)
        val card = s.card
        if (card == null) {
            if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            return@DetailGroup
        }
        val d = card.datos
        val model = card.catalogo
        catalogSummary(model)?.let {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Ficha técnica del modelo (catálogo)", style = MaterialTheme.typography.labelMedium)
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        card.aviso?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        // Lo que la unidad no registra y el catálogo define, se muestra con el valor del catálogo.
        val displacement = d.cilindrada ?: SpecsRules.fixedDisplacement(model)
        val fuel = d.combustible ?: SpecsRules.fixedFuel(model)
        ValuePair(
            "Año", d.anio?.toString(),
            "Cilindrada", when {
                !SpecsRules.hasDisplacement(model, fuel) -> "No aplica (eléctrica)"
                else -> displacement?.let { "$it cc" }
            }
        )
        ValuePair("Transmisión", d.transmision ?: SpecsRules.fixedTransmission(model), "Combustible", fuel)
        DetailValue("Descripción", d.descripcion)
        Text(
            card.actualizadoPor?.let { who ->
                "Actualizado por $who" + (card.actualizadoEn?.let { " · " + limaTimestamp(it) } ?: "")
            } ?: "Aún no se registran características de esta unidad.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!offline && account.can("FICHAS_EDITAR"))
                Button(onClick = { edit = true }, enabled = !s.busy) { Text("Editar") }
            if (!offline && card.actualizadoPor != null)
                OutlinedButton(onClick = { showHistory = true; vm.history() }, enabled = !s.busy) { Text("Historial") }
        }
    }
    val card = s.card
    if (edit && card != null) VehicleSpecsDialog(card, s.busy, { edit = false }) {
        edit = false
        vm.save(it)
    }
    if (showHistory) SpecsHistoryDialog(s) { showHistory = false }
}

@Composable
private fun SpecsHistoryDialog(s: VehicleUi, close: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Historial de características") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (s.busy && s.history == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                val changes = s.history.orEmpty()
                if (!s.busy && s.history != null && changes.isEmpty()) item { Text("Sin cambios registrados.") }
                items(changes) { change ->
                    val d = change.datos
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(change.actor, style = MaterialTheme.typography.titleSmall)
                            Text(limaTimestamp(change.fecha), style = MaterialTheme.typography.bodySmall)
                            Text(
                                listOfNotNull(
                                    d.anio?.let { "Año $it" }, d.cilindrada?.let { "$it cc" },
                                    d.transmision, d.combustible
                                ).joinToString(" · ").ifBlank { "Sin datos técnicos" },
                                style = MaterialTheme.typography.bodyMedium
                            )
                            d.descripcion?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Cerrar") } })
}

@Composable
private fun VehicleSpecsDialog(card: VehicleCard, busy: Boolean, close: () -> Unit, save: (VehicleSpecs) -> Unit) {
    val d = card.datos
    val model = card.catalogo
    val maxYear = remember { limaYear(epochMillis()) + 1 }
    val fixedFuel = SpecsRules.fixedFuel(model)
    val fixedTransmission = SpecsRules.fixedTransmission(model)
    val fixedDisplacement = SpecsRules.fixedDisplacement(model)
    var year by remember { mutableStateOf(d.anio?.toString().orEmpty()) }
    var cc by remember { mutableStateOf((d.cilindrada ?: fixedDisplacement)?.toString().orEmpty()) }
    var transmission by remember { mutableStateOf(fixedTransmission ?: d.transmision) }
    var fuel by remember { mutableStateOf(fixedFuel ?: d.combustible?.takeIf { it in SpecsRules.fuelOptions(model) }) }
    var description by remember { mutableStateOf(d.descripcion.orEmpty()) }
    var errors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val hasDisplacement = SpecsRules.hasDisplacement(model, fuel)
    AlertDialog(onDismissRequest = { if (!busy) close() }, title = { Text("Editar características") }, text = {
        Column(
            Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "Registra solo los datos conocidos. Lo que define el catálogo del modelo no se puede cambiar aquí.",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedTextField(
                year,
                { if (it.length <= 4 && it.all(Char::isDigit)) { year = it; errors = errors - "anio" } },
                label = { Text("Año") },
                placeholder = { Text("Ej. ${maxYear - 1}") },
                singleLine = true,
                isError = "anio" in errors,
                supportingText = { Text(errors["anio"] ?: "Opcional. Entre ${SpecsRules.MIN_YEAR} y $maxYear.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                if (hasDisplacement) cc else "",
                { if (it.length <= 4 && it.all(Char::isDigit)) { cc = it; errors = errors - "cilindrada" } },
                label = { Text("Cilindrada (cc)") },
                singleLine = true,
                enabled = hasDisplacement && fixedDisplacement == null,
                isError = "cilindrada" in errors,
                supportingText = {
                    Text(errors["cilindrada"] ?: when {
                        !hasDisplacement -> "Las motos eléctricas no tienen cilindrada."
                        fixedDisplacement != null -> "Definida por el catálogo del modelo."
                        else -> "Opcional. Entre 1 y 5000 cc."
                    })
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            OptionalChoice(
                "Transmisión", transmission, SpecsRules.transmissions, enabled = fixedTransmission == null,
                note = fixedTransmission?.let { "Según el catálogo: ${model.transmision}." }
            ) { transmission = it }
            OptionalChoice(
                "Combustible", fuel, SpecsRules.fuelOptions(model), enabled = fixedFuel == null,
                note = when {
                    fixedFuel != null -> "El catálogo indica que el modelo es eléctrico."
                    model.combustion -> "El catálogo indica motor a combustión."
                    else -> null
                }
            ) { fuel = it }
            OutlinedTextField(
                description,
                { if (it.length <= SpecsRules.MAX_DESCRIPTION) description = it },
                label = { Text("Descripción") },
                minLines = 2,
                supportingText = { Text("${description.length} / ${SpecsRules.MAX_DESCRIPTION}") },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }, confirmButton = {
        Button(onClick = {
            errors = SpecsRules.errors(year, if (hasDisplacement) cc else "", description, maxYear)
            if (errors.isEmpty()) save(SpecsRules.build(year, cc, transmission, fuel, description, model, d.version))
        }, enabled = !busy) { Text("Guardar") }
    }, dismissButton = { TextButton(onClick = close, enabled = !busy) { Text("Cancelar") } })
}

/** Lista de opciones que permite volver a "Sin registrar" (igual que en la web). */
@Composable
private fun OptionalChoice(
    label: String,
    value: String?,
    options: List<String>,
    enabled: Boolean,
    note: String?,
    change: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box {
            OutlinedButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text("$label: ${value ?: "Sin registrar"}")
            }
            DropdownMenu(expanded, { expanded = false }) {
                DropdownMenuItem(text = { Text("Sin registrar") }, onClick = { expanded = false; change(null) })
                options.forEach { v ->
                    DropdownMenuItem(text = { Text(v) }, onClick = { expanded = false; change(v) })
                }
            }
        }
        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

// ---------------------------------------------------------------- Fotografías

@Composable
internal fun VehiclePhotosSection(
    vm: VehicleViewModel,
    account: Access,
    offline: Boolean,
    pick: ((PhotoSelection) -> Unit) -> Unit
) {
    val s by vm.state.collectAsState()
    var selectionError by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf<VehiclePhoto?>(null) }
    val canEdit = !offline && account.can("FICHAS_EDITAR")
    val photos = s.card?.fotos.orEmpty()
    val current = photos.getOrNull(s.index)
    DetailGroup("Fotografías") {
        selectionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        AreaNotice(s, VehicleArea.PHOTOS)
        if (photos.isEmpty()) {
            Text("Sin fotografías de esta unidad.", style = MaterialTheme.typography.bodyMedium)
        } else {
            val bitmap = remember(s.image) { s.image?.let(::decodeGuideImage) }
            if (bitmap != null) Image(
                bitmap,
                "Fotografía ${s.index + 1} de la motocicleta",
                Modifier.fillMaxWidth().height(240.dp),
                contentScale = ContentScale.Fit
            ) else if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            else Text("No se pudo mostrar la foto.", color = MaterialTheme.colorScheme.error)
            current?.let { p ->
                Text(
                    "Foto ${s.index + 1} de ${photos.size}" + (p.autor?.let { " · $it" } ?: "") + " · " + limaTimestamp(p.fecha),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (photos.size > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { vm.photo(s.index - 1) },
                    enabled = !s.busy && s.index > 0,
                    modifier = Modifier.weight(1f)
                ) { Text("Anterior") }
                OutlinedButton(
                    onClick = { vm.photo(s.index + 1) },
                    enabled = !s.busy && s.index < photos.lastIndex,
                    modifier = Modifier.weight(1f)
                ) { Text("Siguiente") }
            }
        }
        if (canEdit) {
            val full = photos.size >= VehiclePhotoRules.MAX_PHOTOS
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    selectionError = null
                    pick { result ->
                        selectionError = result.error
                        if (result.photos.size == 1) vm.upload(result.photos.first())
                        else if (result.photos.isNotEmpty()) selectionError = "Selecciona una sola foto por envío."
                    }
                }, enabled = !s.busy && !full) { Text("Adjuntar (${photos.size}/${VehiclePhotoRules.MAX_PHOTOS})") }
                if (current != null) OutlinedButton(onClick = { confirmRemove = current }, enabled = !s.busy) {
                    Text("Quitar esta foto")
                }
            }
            Text(
                if (full) "Ya tiene ${VehiclePhotoRules.MAX_PHOTOS} fotos. Quita una para adjuntar otra." else VehiclePhotoRules.HINT,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    confirmRemove?.let { photo ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text("Quitar foto") },
            text = { Text("La foto dejará de verse en la ficha de esta moto, en el móvil y en la web. Quedará registrado quién la quitó.") },
            confirmButton = {
                Button(onClick = { confirmRemove = null; vm.removePhoto(photo.id) }, enabled = !s.busy) { Text("Quitar") }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text("Cancelar") } })
    }
}

// ---------------------------------------------------------------- Recorrido

@Composable
internal fun VehicleJourneyButton(vm: VehicleViewModel, account: Access) {
    if (!account.can(READ_LOCATIONS)) return
    val s by vm.state.collectAsState()
    var showJourney by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { showJourney = true; vm.journey() }, enabled = !s.busy) { Text("Ver recorrido completo") }
    if (showJourney) AlertDialog(
        onDismissRequest = { showJourney = false },
        title = { Text("Recorrido completo") },
        text = {
            LazyColumn(
                Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (s.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                s.errors[VehicleArea.JOURNEY]?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
                s.journey?.let { j ->
                    item { Text("Ubicación: " + j["ubicacionActual"]?.jsonPrimitive?.contentOrNull.orEmpty()) }
                    items(j["eventos"]?.jsonArray.orEmpty()) { event ->
                        val e = event.jsonObject;
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(
                                Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    e["titulo"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(e["detalle"]?.jsonPrimitive?.contentOrNull.orEmpty())
                                Text(
                                    listOfNotNull(
                                        e["origen"]?.jsonPrimitive?.contentOrNull,
                                        e["destino"]?.jsonPrimitive?.contentOrNull
                                    ).joinToString(" → ")
                                )
                                Text(
                                    e["responsable"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    limaTimestamp(e["fecha"]?.jsonPrimitive?.contentOrNull.orEmpty()),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { showJourney = false }) { Text("Cerrar") } })
}

internal fun vehicleStateLabel(s: String) = mapOf(
    "DISPONIBLE" to "Disponible",
    "BLOQUEADA" to "Inactiva · bloqueada",
    "EN_REVISION" to "En revisión",
    "VENDIDA" to "Vendida",
    "ASIGNADA" to "Asignada",
    "EN_TRANSITO" to "En tránsito",
    "SIN_UBICACION" to "Sin ubicación",
    "PAGO_PENDIENTE" to "Pago pendiente de revisión"
)[s] ?: s.replace('_', ' ')

@Composable
internal fun SimpleChoice(
    label: String,
    value: String,
    options: List<String>,
    enabled: Boolean,
    change: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (value.isBlank()) "Seleccionar $label" else "$label: $value") };
        DropdownMenu(
            expanded,
            { expanded = false }) {
            options.forEach { v ->
                DropdownMenuItem(
                    text = { Text(v) },
                    onClick = {
                        expanded = false;
                        change(v)
                    })
            }
        }
    }
}
