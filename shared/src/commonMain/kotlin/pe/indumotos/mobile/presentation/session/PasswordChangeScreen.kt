package pe.indumotos.mobile.presentation.session

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pe.indumotos.mobile.domain.PasswordPolicy
import pe.indumotos.mobile.presentation.LogisticsViewModel
import pe.indumotos.mobile.presentation.UiState
import pe.indumotos.mobile.ui.*

/**
 * Pantalla obligatoria cuando la cuenta ingresó con una contraseña temporal que entregó Administración.
 * El servidor no permite otra operación hasta reemplazarla; aquí solo se puede crear la nueva o cerrar sesión.
 */
@Composable
internal fun PasswordChange(state: UiState, vm: LogisticsViewModel) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val user = state.access?.nombreUsuario.orEmpty()

    @Composable
    fun PasswordField(value: String, change: (String) -> Unit, label: String, last: Boolean = false) =
        OutlinedTextField(
            value,
            change,
            label = { Text(label) },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                autoCorrectEnabled = false,
                imeAction = if (last) ImeAction.Done else ImeAction.Next
            ),
            singleLine = true,
            enabled = !state.busy,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { visible = !visible }) {
                    Icon(
                        if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        if (visible) "Ocultar contraseñas" else "Mostrar contraseñas"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

    Box(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.widthIn(max = 440.dp).fillMaxWidth().fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Brand(Modifier.fillMaxWidth().height(96.dp))
            Spacer(Modifier.height(20.dp))
            Text("Crea tu contraseña", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Hola, $user. Ingresaste con una contraseña temporal entregada por Administración. " +
                        "Para continuar, crea una contraseña nueva que solo tú conozcas.",
                color = Muted,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(22.dp))
            PasswordField(current, { current = it }, "Contraseña temporal")
            Spacer(Modifier.height(12.dp))
            PasswordField(new, { new = it }, "Contraseña nueva")
            Spacer(Modifier.height(12.dp))
            PasswordField(confirmation, { confirmation = it }, "Confirmar contraseña nueva", last = true)
            Spacer(Modifier.height(14.dp))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("La contraseña nueva debe tener:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                PasswordPolicy.checks(new).forEach { (rule, ok) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (ok) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            if (ok) "Cumple" else "Falta",
                            Modifier.size(16.dp),
                            tint = if (ok) MaterialTheme.colorScheme.primary else Muted
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(rule, fontSize = 12.sp, color = if (ok) MaterialTheme.colorScheme.onSurface else Muted)
                    }
                }
                Text(
                    "No uses tu nombre ni tu usuario.",
                    fontSize = 12.sp,
                    color = Muted
                )
            }
            Spacer(Modifier.height(12.dp))
            state.error?.let { Notice(it, true) }
            state.message?.let { Notice(it, false) }
            Button(
                onClick = { vm.changePassword(current, new, confirmation) },
                enabled = !state.busy && current.isNotEmpty() && new.isNotEmpty() && confirmation.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Ink)
            ) {
                if (state.busy) CircularProgressIndicator(Modifier.size(22.dp), color = Ink)
                else Text("Guardar contraseña", fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = vm::logout, enabled = !state.busy) { Text("Cerrar sesión") }
            Spacer(Modifier.height(12.dp))
            Text(
                "La contraseña temporal vence a las 72 horas. Si venció, pide a Administración que te asigne una nueva.",
                fontSize = 11.sp,
                color = Muted,
                lineHeight = 18.sp
            )
        }
    }
}
