package pe.indumotos.mobile.presentation.session

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pe.indumotos.mobile.presentation.LogisticsViewModel
import pe.indumotos.mobile.ui.*

/**
 * «Olvidé mi contraseña», igual que en la web: la persona envía su usuario y su documento; Administración aprueba
 * la solicitud en Trabajadores y le entrega en persona una contraseña temporal, que deberá cambiar al ingresar.
 * La respuesta es la misma exista o no la cuenta. No se envían correos.
 */
@Composable
internal fun RecoveryDialog(vm: LogisticsViewModel, backendUrl: String, initialUser: String, onClose: () -> Unit) {
    val state by vm.recovery.collectAsState()
    var user by remember { mutableStateOf(initialUser.trim()) }
    var document by remember { mutableStateOf("") }
    fun close() {
        vm.closeRecovery()
        onClose()
    }
    AlertDialog(
        onDismissRequest = { if (!state.busy) close() },
        title = { Text(if (state.sent == null) "Recupera tu acceso" else "Solicitud enviada") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val sent = state.sent
                if (sent == null) {
                    Text(
                        "Escribe tu usuario y tu DNI. Tu solicitud llegará a Administración; cuando la apruebe, te " +
                                "entregará una contraseña temporal. Al ingresar, la app te pedirá crear una nueva.",
                        fontSize = 13.sp,
                        lineHeight = 20.sp
                    )
                    OutlinedTextField(
                        user,
                        { user = it.take(160) },
                        label = { Text("Usuario") },
                        singleLine = true,
                        enabled = !state.busy,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        document,
                        { document = it.take(20) },
                        label = { Text("DNI o documento") },
                        singleLine = true,
                        enabled = !state.busy,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                    Text(
                        "Si eres el administrador y no puedes ingresar, comunícate con soporte técnico.",
                        fontSize = 11.sp,
                        color = Muted,
                        lineHeight = 17.sp
                    )
                } else {
                    Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                    Text(sent, fontSize = 13.sp, lineHeight = 20.sp)
                    Text(
                        "Acércate a Administración para recibir tu contraseña temporal. La solicitud vence en 24 horas.",
                        fontSize = 12.sp,
                        color = Muted,
                        lineHeight = 18.sp
                    )
                }
            }
        },
        confirmButton = {
            if (state.sent == null) Button(
                onClick = { vm.requestRecovery(backendUrl, user, document) },
                enabled = !state.busy,
                colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Ink)
            ) { Text(if (state.busy) "Enviando…" else "Enviar solicitud") }
            else TextButton(onClick = ::close) { Text("Volver al ingreso") }
        },
        dismissButton = {
            if (state.sent == null) TextButton(onClick = ::close, enabled = !state.busy) { Text("Cancelar") }
        }
    )
}
