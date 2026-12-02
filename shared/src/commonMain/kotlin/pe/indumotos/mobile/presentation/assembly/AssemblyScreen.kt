package pe.indumotos.mobile.presentation.assembly

import androidx.compose.foundation.layout.*
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
 * Módulo de campo del mecánico: ve sus pedidos de ensamblaje y, desde el taller, guarda «Armando», «En espera»
 * (con motivo) o «Armada» (con confirmación). Crear pedidos y coordinar reposiciones sigue en la web.
 */
@Composable
fun AssemblyScreen(account: Access, expired: () -> Unit) {
    val vm: AssemblyViewModel = koinViewModel()
    val state by vm.state.collectAsState()
    LocalSystemBack.current(state.selected != null && !state.busy) { vm.close() }
    DisposableEffect(account.usuarioId) { onDispose { vm.reset() } }
    LaunchedEffect(account.usuarioId) {
        vm.reset()
        vm.list()
    }
    LaunchedEffect(state.expired) { if (state.expired) expired() }
    val selected = state.selected
    // Con la lista a la vista y la app en pantalla, se actualiza sola cada 10 s (igual que la web).
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(account.usuarioId, selected == null) {
        if (selected == null) lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                kotlinx.coroutines.delay(AUTO_REFRESH_MS)
                vm.refresh()
            }
        }
    }
    // El mecánico guarda el avance; Facturación (coordina) solo sigue los pedidos, como en la web.
    val mechanic = account.permisos.any { it.codigo == PREPARE_UNITS && it.permitido }
    Column(Modifier.fillMaxSize()) {
        if (selected != null) Surface(tonalElevation = 2.dp) {
            OutlinedButton(
                onClick = vm::close,
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).heightIn(min = 48.dp)
            ) { Text(if (mechanic) "← Volver a mis pedidos" else "← Volver a los pedidos") }
        }
        if (selected == null) OrderList(state, vm, mechanic) else OrderDetail(state, selected, vm, mechanic)
    }
}

internal const val AUTO_REFRESH_MS = 10_000L

@Composable
private fun Messages(state: AssemblyState) {
    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp)) }
    state.message?.let { Text(it, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(vertical = 8.dp)) }
}

@Composable
private fun StateLabel(state: String) {
    val done = state == AssemblyFlow.DONE
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (done) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            AssemblyFlow.label(state),
            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (done) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun OrderList(state: AssemblyState, vm: AssemblyViewModel, mechanic: Boolean) {
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Messages(state)
            Text(Module.ASSEMBLY.title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(
                (if (mechanic) "Motos en caja que Facturación te pidió armar. Guarda el avance apenas cambie, desde el taller. "
                else "Pedidos enviados a los mecánicos y su avance. Crear un pedido se hace en la web. ") +
                    "La lista se actualiza sola cada 10 segundos, como en la web.",
                fontSize = 13.sp,
                color = Muted
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = vm::list, enabled = !state.busy) { Text("Actualizar") }
        }
        items(state.orders, key = { it.id }) { order ->
            OutlinedCard(onClick = { if (!state.busy) vm.select(order.id) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Pedido #${order.id}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        StateLabel(order.estado)
                    }
                    Text("${order.marca} ${order.modelo} · ${order.color}", fontSize = 15.sp)
                    Text("Chasis: ${order.chasis}", fontSize = 13.sp)
                    Text(
                        listOfNotNull(order.solicitante?.let { "Pedido por $it" }, order.fecha?.let(::limaTimestamp))
                            .joinToString(" · "),
                        fontSize = 12.sp,
                        color = Muted
                    )
                    // Mismas columnas que la web: mecánico, lectura, estado guardado e indicaciones.
                    AssemblyText.details(order).forEach { Text(it, fontSize = 12.sp, color = Muted) }
                    Text("Ver pedido →", fontSize = 12.sp)
                }
            }
        }
        if (state.orders.isEmpty() && !state.busy && state.error == null) item {
            if (mechanic) EmptyState(
                "No tienes pedidos de ensamblaje",
                "Cuando Facturación te asigne una moto en caja para armar, aparecerá aquí."
            ) else EmptyState(
                "No hay pedidos de ensamblaje",
                "Los pedidos que se envíen a los mecánicos desde la web aparecerán aquí con su avance."
            )
        }
    }
}

@Composable
private fun OrderDetail(state: AssemblyState, order: AssemblyOrder, vm: AssemblyViewModel, mechanic: Boolean) {
    var chosen by remember(order.id, order.estado, order.actualizadoEn) { mutableStateOf(AssemblyFlow.initialChoice(order.estado)) }
    var reason by remember(order.id, order.estado, order.actualizadoEn) { mutableStateOf("") }
    var confirmed by remember(order.id, order.estado, order.actualizadoEn) { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Messages(state)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Pedido #${order.id}", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                StateLabel(order.estado)
            }
        }
        item {
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Motocicleta", fontWeight = FontWeight.SemiBold)
                    Text("${order.marca} ${order.modelo} · ${order.color}", fontSize = 15.sp)
                    Text("Chasis: ${order.chasis}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        listOfNotNull(
                            order.solicitante?.let { "Pedido por $it" },
                            order.fecha?.let(::limaTimestamp),
                            order.mecanico.takeIf { it.isNotBlank() }?.let { "Mecánico: $it" }
                        ).joinToString(" · "),
                        fontSize = 12.sp,
                        color = Muted
                    )
                    AssemblyText.reading(order)?.let { Text(it, fontSize = 12.sp, color = Muted) }
                    AssemblyText.saved(order)?.let { Text(it, fontSize = 12.sp, color = Muted) }
                    order.reposicionId?.let { Text("Reposición de tienda #$it", fontSize = 12.sp, color = Muted) }
                    order.observacion?.takeIf { it.isNotBlank() }?.let {
                        HorizontalDivider()
                        Text("Indicaciones", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(it, fontSize = 13.sp)
                    }
                }
            }
        }
        // Solo el mecánico guarda el avance; quien coordina lo sigue (la API lo exige igual).
        if (mechanic && AssemblyFlow.editable(order.estado)) item {
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Guardar avance", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssemblyFlow.choices.forEach { option ->
                            FilterChip(
                                selected = chosen == option,
                                onClick = { chosen = option },
                                label = { Text(AssemblyFlow.label(option)) },
                                enabled = !state.busy
                            )
                        }
                    }
                    if (AssemblyFlow.needsReason(order.estado, chosen) && chosen != order.estado) OutlinedTextField(
                        reason,
                        { reason = it.take(1000) },
                        label = {
                            Text(if (order.estado == AssemblyFlow.DONE) "Motivo de la corrección" else "Motivo de la espera")
                        },
                        enabled = !state.busy,
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    // Toda la fila marca la confirmación: en el taller es más fácil que tocar solo la casilla.
                    if (chosen == AssemblyFlow.DONE && order.estado != AssemblyFlow.DONE) Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(confirmed, enabled = !state.busy, role = Role.Checkbox) { confirmed = it },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(confirmed, null, enabled = !state.busy)
                        Text("Confirmo que esta moto está completamente armada.", fontSize = 13.sp)
                    }
                    Text("La fecha y hora se guardan automáticamente.", fontSize = 11.sp, color = Muted)
                    Button(
                        onClick = { vm.advance(chosen, reason, confirmed) },
                        enabled = !state.busy && chosen != order.estado,
                        colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Ink),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Guardar estado", fontWeight = FontWeight.SemiBold) }
                }
            }
        }
        item { Text("Historial del pedido", fontWeight = FontWeight.SemiBold) }
        if (state.events.isEmpty()) item { Text("Sin cambios de estado registrados.", fontSize = 13.sp, color = Muted) }
        items(state.events) { event ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(AssemblyFlow.label(event.estado), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(
                    listOfNotNull(event.actor, event.fecha?.let(::limaTimestamp)).joinToString(" · "),
                    fontSize = 12.sp,
                    color = Muted
                )
                event.motivo?.takeIf { it.isNotBlank() }?.let { Text("Motivo: $it", fontSize = 12.sp) }
            }
        }
    }
}
