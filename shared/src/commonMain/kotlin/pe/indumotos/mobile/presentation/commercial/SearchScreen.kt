package pe.indumotos.mobile.presentation.commercial

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koin.compose.viewmodel.koinViewModel
import pe.indumotos.mobile.LocalSystemBack
import pe.indumotos.mobile.domain.*
import pe.indumotos.mobile.ui.*

/**
 * «Buscar motos» para Comercial: dónde está cada moto y si se puede ofrecer, con los mismos filtros y textos
 * que la web. Solo consulta; solicitar una venta sigue en la web.
 */
@Composable
fun SearchScreen(account: Access, expired: () -> Unit) {
    val vm: SearchViewModel = koinViewModel()
    val state by vm.state.collectAsState()
    DisposableEffect(account.usuarioId) { onDispose { vm.reset() } }
    LaunchedEffect(account.usuarioId) {
        vm.reset()
        vm.start()
    }
    LaunchedEffect(state.expired) { if (state.expired) expired() }
    LocalSystemBack.current(state.selected != null) { vm.close() }

    var chassis by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("") }
    var place by remember { mutableStateOf<Long?>(null) }
    fun filter() = CommercialFilter(chassis.trim(), brand, model, color, place)
    val all = "" // Opción vacía = sin filtrar, como «Todas» en la web.

    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(Module.SEARCH.title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("Consulta dónde está cada moto y si puedes ofrecerla.", fontSize = 13.sp, color = Muted)
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
        }
        item {
            OutlinedTextField(
                chassis, { chassis = it },
                label = { Text("Chasis (completo o últimos 4)") },
                singleLine = true, enabled = !state.busy, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OptionSelect("Marca", listOf(all) + CommercialText.brands(state.options), brand, {
                brand = it; model = ""; color = ""
            }, mapOf(all to "Todas las marcas"))
            Spacer(Modifier.height(8.dp))
            OptionSelect("Modelo", listOf(all) + CommercialText.models(state.options, brand), model, {
                model = it; color = ""
            }, mapOf(all to "Todos los modelos"))
            Spacer(Modifier.height(8.dp))
            OptionSelect("Color", listOf(all) + CommercialText.colors(state.options, brand, model), color, {
                color = it
            }, mapOf(all to "Todos los colores"))
            Spacer(Modifier.height(8.dp))
            OptionSelect(
                "Ubicación",
                listOf(all) + state.places.map { it.id.toString() },
                place?.toString() ?: all,
                { place = it.toLongOrNull() },
                mapOf(all to "Todas las ubicaciones") + state.places.associate { it.id.toString() to it.nombre }
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { vm.search(filter()) }, enabled = !state.busy) { Text("Buscar") }
                OutlinedButton(onClick = {
                    chassis = ""; brand = ""; model = ""; color = ""; place = null
                    vm.clear()
                }, enabled = !state.busy) { Text("Limpiar") }
            }
            state.result?.let {
                Text("${it.totalElementos} motos encontradas", fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 8.dp))
            }
        }
        items(state.result?.items.orEmpty(), key = { it.id }) { m ->
            OutlinedCard(onClick = { vm.open(m) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${m.marca} ${m.modelo}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        StateChip(m)
                    }
                    Text(m.color, fontSize = 13.sp)
                    Text("Condición: ${CommercialText.condition(m)}", fontSize = 13.sp)
                    Text(CommercialText.location(m), fontSize = 13.sp)
                    Text("Chasis: ${m.chasis}", fontSize = 12.sp, color = Muted)
                    Text("Ver ficha →", fontSize = 12.sp)
                }
            }
        }
        if (!state.busy && state.result?.items?.isEmpty() == true) item {
            EmptyState("No hay coincidencias", "Prueba otra combinación o limpia los filtros.")
        }
        state.result?.let { r ->
            if (r.totalElementos > 0) item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { vm.search(state.filter, r.pagina - 1) }, enabled = !state.busy && r.pagina > 0) { Text("Anterior") }
                    Text("${r.pagina + 1} / ${vm.pages()}")
                    OutlinedButton(
                        onClick = { vm.search(state.filter, r.pagina + 1) },
                        enabled = !state.busy && r.pagina + 1 < vm.pages()
                    ) { Text("Siguiente") }
                }
            }
        }
    }
    state.selected?.let { m -> BikeDialog(m) { vm.close() } }
}

@Composable
private fun StateChip(m: CommercialBike) {
    val ok = CommercialText.available(m)
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (ok) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            CommercialText.state(m),
            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (ok) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** «Datos de la moto» de la web: identificación, estado actual, ubicación, condición y motivo si no está disponible. */
@Composable
private fun BikeDialog(m: CommercialBike, close: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text("${m.marca} ${m.modelo}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Identificación", fontWeight = FontWeight.SemiBold)
                CommercialText.identification(m).forEach { (k, v) -> Text("$k: $v", fontSize = 13.sp) }
                HorizontalDivider()
                Text("Estado actual: ${CommercialText.state(m)}", fontWeight = FontWeight.SemiBold)
                Text(CommercialText.summary(m), fontSize = 13.sp)
                Text("Ubicación actual: ${m.ubicacion?.takeIf { it.isNotBlank() } ?: "Por confirmar"}", fontSize = 13.sp)
                Text("Condición de la moto: ${CommercialText.condition(m)}", fontSize = 13.sp)
                CommercialText.blockReason(m)?.let {
                    Text("Por qué no está disponible: $it", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                }
                m.actualizadoEn?.let { Text("Actualizado: ${limaTimestamp(it)}", fontSize = 12.sp, color = Muted) }
                Text("Para solicitar la venta de esta moto, usa la web.", fontSize = 12.sp, color = Muted)
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Cerrar") } }
    )
}
