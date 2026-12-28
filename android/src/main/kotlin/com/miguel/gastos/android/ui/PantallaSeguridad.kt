package com.miguel.gastos.android.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miguel.gastos.android.seguridad.Biometria
import com.miguel.gastos.android.seguridad.Bloqueo
import com.miguel.gastos.android.seguridad.Intento
import com.miguel.gastos.android.viewmodel.AjustesViewModel
import kotlinx.coroutines.launch

private enum class Accion(val titulo: String) {
    CREAR("Crear contraseña"), CAMBIAR("Cambiar contraseña"), QUITAR("Quitar contraseña")
}

private val ESPERAS = mapOf(0 to "Siempre", 60 to "Después de 1 minuto", 300 to "Después de 5 minutos")

@Composable
fun PantallaSeguridad(viewModel: AjustesViewModel, bloqueo: Bloqueo, onVolver: () -> Unit) {
    val estado by bloqueo.estado.collectAsStateWithLifecycle()
    val actividad = LocalActivity.current as? FragmentActivity
    var accion by remember { mutableStateOf<Accion?>(null) }

    Pantalla("Seguridad", viewModel, onVolver = onVolver) { margen ->
        Column(
            Modifier.fillMaxSize().padding(margen).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!estado.conContrasena) {
                Text("Pide una contraseña para abrir la app. Después podrás usar también tu huella o tu rostro.")
                if (!Biometria.hayBloqueoDelTelefono(actividad)) {
                    Text("Este teléfono no tiene PIN ni patrón, así que no podrás recuperar el acceso si la olvidas.")
                }
                Button({ accion = Accion.CREAR }, Modifier.fillMaxWidth()) { Text(Accion.CREAR.titulo) }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val disponible = Biometria.disponible(actividad)
                    Column(Modifier.weight(1f)) {
                        Text("Usar huella o rostro")
                        if (!disponible) Text("Regístralos antes en los ajustes del teléfono.")
                    }
                    Switch(
                        checked = estado.biometria && disponible,
                        enabled = disponible,
                        onCheckedChange = { activar ->
                            if (!activar) bloqueo.usarBiometria(false)
                            else if (actividad != null) {
                                Biometria.pedir(actividad, "Confirma tu huella o tu rostro") { bloqueo.usarBiometria(true) }
                            }
                        },
                    )
                }
                Selector(
                    "Pedir al volver a la app", estado.espera, ESPERAS.keys.toList(), { ESPERAS[it].orEmpty() },
                    bloqueo::elegirEspera,
                )
                OutlinedButton({ accion = Accion.CAMBIAR }, Modifier.fillMaxWidth()) { Text(Accion.CAMBIAR.titulo) }
                OutlinedButton({ accion = Accion.QUITAR }, Modifier.fillMaxWidth()) { Text(Accion.QUITAR.titulo) }
                Text("Mientras haya contraseña no se podrán hacer capturas de pantalla de la app.")
            }
        }
    }
    accion?.let { DialogoContrasena(it, bloqueo) { accion = null } }
}

@Composable
private fun DialogoContrasena(accion: Accion, bloqueo: Bloqueo, onCerrar: () -> Unit) {
    // A propósito sin rememberSaveable: las contraseñas no deben guardarse en el estado de la pantalla.
    var actual by remember { mutableStateOf("") }
    var nueva by remember { mutableStateOf("") }
    var repetida by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    val alcance = rememberCoroutineScope()

    fun aceptar() {
        if (ocupado) return
        if (accion != Accion.QUITAR) {
            error = when {
                nueva.length < Bloqueo.MINIMO -> "Usa al menos ${Bloqueo.MINIMO} caracteres."
                nueva != repetida -> "Las contraseñas no coinciden."
                else -> null
            }
            if (error != null) return
        }
        ocupado = true
        alcance.launch {
            val intento = if (accion == Accion.CREAR) Intento.Correcto else bloqueo.comprobar(actual)
            when (intento) {
                Intento.Correcto -> {
                    if (accion == Accion.QUITAR) bloqueo.quitar() else bloqueo.definir(nueva)
                    onCerrar()
                }
                Intento.Incorrecto -> error = "La contraseña actual no es correcta."
                is Intento.Esperar -> error = "Demasiados intentos. Espera ${intento.segundos} segundos."
            }
            ocupado = false
        }
    }

    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text(accion.titulo) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (accion != Accion.CREAR) CampoContrasena("Contraseña actual", actual, { actual = it; error = null })
                if (accion != Accion.QUITAR) {
                    CampoContrasena("Contraseña nueva", nueva, { nueva = it; error = null })
                    CampoContrasena("Repite la contraseña", repetida, { repetida = it; error = null })
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(::aceptar, enabled = !ocupado) { Text(if (accion == Accion.QUITAR) "Quitar" else "Guardar") }
        },
        dismissButton = { TextButton(onCerrar) { Text("Cancelar") } },
    )
}
