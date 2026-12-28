package com.miguel.gastos.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.miguel.gastos.android.R
import com.miguel.gastos.util.Calculadora
import com.miguel.gastos.util.Dinero

private val FILAS = listOf("C${Calculadora.BORRAR}÷×", "789−", "456+", "123.", "0=")
private val NOMBRES = mapOf(
    'C' to "Borrar todo", Calculadora.BORRAR to "Borrar", '÷' to "Dividir", '×' to "Multiplicar", '−' to "Restar",
    '+' to "Sumar", '.' to "Punto decimal", '=' to "Usar resultado",
)

/**
 * Calculadora a pantalla completa. Al pulsar `=` entrega el resultado en centavos a [onResultado]; al cerrarla no
 * cambia nada.
 */
@Composable
fun PantallaCalculadora(inicial: String, onResultado: (Long) -> Unit, onCerrar: () -> Unit) {
    // Solo parte del texto del campo si es un monto que la calculadora entiende.
    var texto by rememberSaveable { mutableStateOf(Dinero.parsear(inicial)?.takeIf { it > 0 }?.let(Dinero::aTexto).orEmpty()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    fun pulsar(tecla: Char) {
        error = null
        when (tecla) {
            'C' -> texto = ""
            '=' -> {
                val resultado = Calculadora.evaluar(texto)
                when {
                    resultado == null -> error = "No se puede calcular."
                    resultado <= 0 -> error = "El resultado debe ser mayor que cero."
                    else -> onResultado(resultado)
                }
            }
            else -> texto = Calculadora.pulsar(texto, tecla)
        }
    }

    Dialog(onDismissRequest = onCerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val ventana = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            ventana?.setWindowAnimations(R.style.VentanaCompleta)
            ventana?.setDimAmount(0f)
        }
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onCerrar) { Icon(Icons.Filled.Close, contentDescription = "Cerrar calculadora") }
                Spacer(Modifier.weight(1f))
                Text(
                    texto.ifEmpty { "0" }, Modifier.fillMaxWidth(),
                    textAlign = TextAlign.End, style = MaterialTheme.typography.displaySmall,
                )
                val previo = Calculadora.evaluar(texto)?.takeIf { Calculadora.esOperacion(texto) }
                Text(
                    error ?: previo?.let { "= ${Dinero.aTexto(it)}" }.orEmpty(),
                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FILAS.forEach { fila ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        fila.forEach { tecla ->
                            val modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                                .semantics { NOMBRES[tecla]?.let { contentDescription = it } }
                            val simbolo = @Composable { Text(tecla.toString(), style = MaterialTheme.typography.headlineSmall) }
                            if (tecla == '=') Button({ pulsar(tecla) }, modifier) { simbolo() }
                            else FilledTonalButton({ pulsar(tecla) }, modifier) { simbolo() }
                        }
                    }
                }
            }
        }
    }
}
