package com.miguel.gastos.android.ui

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miguel.gastos.android.R
import com.miguel.gastos.android.seguridad.Biometria
import com.miguel.gastos.android.seguridad.Bloqueo
import com.miguel.gastos.android.seguridad.Intento
import kotlinx.coroutines.launch

/** Muestra [contenido] solo con la app desbloqueada. */
@Composable
fun ConBloqueo(bloqueo: Bloqueo, contenido: @Composable () -> Unit) {
    val estado by bloqueo.estado.collectAsStateWithLifecycle()
    val actividad = LocalActivity.current

    // Con contraseña, Android tampoco muestra la app en la lista de recientes ni permite capturas.
    DisposableEffect(actividad, estado.conContrasena) {
        val ventana = actividad?.window
        if (estado.conContrasena) ventana?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else ventana?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { }
    }

    var abierta by remember { mutableStateOf(!estado.bloqueada) }
    if (!estado.bloqueada) abierta = true
    if (!abierta) {
        PantallaBloqueo(bloqueo)
        return
    }
    // Al volver a bloquear, la app sigue debajo (sin dibujarse) para no perder lo que se estaba escribiendo.
    Box(Modifier.drawWithContent { if (!estado.bloqueada) drawContent() }) { contenido() }
    if (estado.bloqueada) {
        Dialog(
            onDismissRequest = { actividad?.moveTaskToBack(true) },
            properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
        ) { PantallaBloqueo(bloqueo) }
    }
}

@Composable
private fun PantallaBloqueo(bloqueo: Bloqueo) {
    val estado by bloqueo.estado.collectAsStateWithLifecycle()
    val actividad = LocalActivity.current as? FragmentActivity
    val alcance = rememberCoroutineScope()
    var texto by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var comprobando by remember { mutableStateOf(false) }
    var recuperando by remember { mutableStateOf(false) }
    val conBiometria = estado.biometria && Biometria.disponible(actividad)

    fun pedirBiometria() {
        if (actividad != null) Biometria.pedir(actividad, "Desbloquear la app") { bloqueo.desbloquear() }
    }

    fun entrar() {
        if (comprobando || texto.isEmpty()) return
        comprobando = true
        alcance.launch {
            when (val intento = bloqueo.comprobar(texto)) {
                Intento.Correcto -> bloqueo.desbloquear()
                Intento.Incorrecto -> error = "Contraseña incorrecta."
                is Intento.Esperar -> error = "Demasiados intentos. Espera ${intento.segundos} segundos."
            }
            texto = ""
            comprobando = false
        }
    }

    LaunchedEffect(Unit) { if (conBiometria) pedirBiometria() }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Icon(
                painterResource(R.drawable.ic_logo),
                contentDescription = null,
                Modifier.size(144.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
            CampoContrasena("Contraseña", texto, { texto = it; error = null }, error, ::entrar)
            Button(::entrar, Modifier.fillMaxWidth(), enabled = texto.isNotEmpty() && !comprobando) { Text("Entrar") }
            if (conBiometria) OutlinedButton(::pedirBiometria, Modifier.fillMaxWidth()) { Text("Usar huella o rostro") }
            if (Biometria.hayBloqueoDelTelefono(actividad)) {
                TextButton({ recuperando = true }) { Text("Olvidé mi contraseña") }
            }
        }
    }

    if (recuperando && actividad != null) {
        DialogoConfirmar(
            "Olvidé mi contraseña",
            "Confirma con el bloqueo de tu teléfono. Se quitará la contraseña de la app y podrás crear otra en " +
                "Ajustes. Tus datos no cambian.",
            "Continuar",
            onConfirmar = {
                Biometria.pedir(actividad, "Quitar la contraseña", conBloqueoDelTelefono = true) { bloqueo.quitar() }
            },
            onCerrar = { recuperando = false },
        )
    }
}

@Composable
fun CampoContrasena(etiqueta: String, valor: String, onCambio: (String) -> Unit, error: String? = null, onListo: () -> Unit = {}) =
    OutlinedTextField(
        valor, onCambio, Modifier.fillMaxWidth(),
        label = { Text(etiqueta) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onListo() }),
    )
