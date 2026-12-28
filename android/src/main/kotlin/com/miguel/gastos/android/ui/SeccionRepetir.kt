package com.miguel.gastos.android.ui

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.miguel.gastos.model.Frecuencia
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.Recurrente
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import java.io.Serializable

enum class FinRepeticion(val titulo: String) { NUNCA("Sin fin"), CUOTAS("Cuotas"), FECHA("Hasta una fecha") }

/** Lo que el usuario eligió sobre la repetición. Es `Serializable` para conservarse al girar la pantalla. */
data class Repeticion(
    val frecuencia: Frecuencia? = null,
    val intervalo: String = "1",
    val fin: FinRepeticion = FinRepeticion.NUNCA,
    val cuotas: String = "",
    val hasta: String? = null,
) : Serializable {

    fun error(): String? = when {
        frecuencia == null -> null
        intervalo.trim().toIntOrNull() == null -> "Escribe cada cuánto se repite."
        fin == FinRepeticion.CUOTAS && cuotas.trim().toIntOrNull() == null -> "Escribe el número de cuotas."
        fin == FinRepeticion.FECHA && hasta == null -> "Elige la fecha final."
        else -> null
    }

    /** Requiere una [frecuencia] y que no haya [error]. */
    fun regla(movimiento: Movimiento, id: Long) = Recurrente(
        movimiento = movimiento,
        frecuencia = checkNotNull(frecuencia),
        intervalo = intervalo.trim().toInt(),
        fechaFin = hasta?.takeIf { fin == FinRepeticion.FECHA }?.let(LocalDate::parse),
        cuotasTotal = cuotas.trim().toIntOrNull().takeIf { fin == FinRepeticion.CUOTAS },
        id = id,
    )

    companion object {
        fun de(r: Recurrente) = Repeticion(
            frecuencia = r.frecuencia,
            intervalo = r.intervalo.toString(),
            fin = when {
                r.cuotasTotal != null -> FinRepeticion.CUOTAS
                r.fechaFin != null -> FinRepeticion.FECHA
                else -> FinRepeticion.NUNCA
            },
            cuotas = r.cuotasTotal?.toString().orEmpty(),
            hasta = r.fechaFin?.toString(),
        )
    }
}

/** Por ejemplo, `Cada mes` o `Cada 2 semanas`. */
fun textoFrecuencia(frecuencia: Frecuencia, intervalo: Int): String {
    val (uno, varios) = when (frecuencia) {
        Frecuencia.SEMANAL -> "semana" to "semanas"
        Frecuencia.MENSUAL -> "mes" to "meses"
        Frecuencia.ANUAL -> "año" to "años"
    }
    return if (intervalo == 1) "Cada $uno" else "Cada $intervalo $varios"
}

/** [obligatoria] oculta "No se repite", al crear o editar una regla. */
@Composable
fun SeccionRepetir(valor: Repeticion, obligatoria: Boolean, onCambiar: (Repeticion) -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SelectorFrecuencia(valor, obligatoria, onCambiar)
        AnimatedVisibility(valor.frecuencia != null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val numerico = KeyboardOptions(keyboardType = KeyboardType.Number)
                val pregunta = when (valor.frecuencia) {
                    Frecuencia.SEMANAL -> "Cada cuántas semanas"
                    Frecuencia.ANUAL -> "Cada cuántos años"
                    else -> "Cada cuántos meses"
                }
                OutlinedTextField(
                    valor.intervalo, { onCambiar(valor.copy(intervalo = it)) }, Modifier.fillMaxWidth(),
                    label = { Text(pregunta) },
                    singleLine = true, keyboardOptions = numerico,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FinRepeticion.entries.forEach {
                        FilterChip(valor.fin == it, { onCambiar(valor.copy(fin = it)) }, { Text(it.titulo) })
                    }
                }
                when (valor.fin) {
                    FinRepeticion.NUNCA -> {}
                    FinRepeticion.CUOTAS -> OutlinedTextField(
                        valor.cuotas, { onCambiar(valor.copy(cuotas = it)) }, Modifier.fillMaxWidth(),
                        label = { Text("Número de cuotas") }, singleLine = true, keyboardOptions = numerico,
                        supportingText = { Text("El monto de arriba es el de cada cuota.") },
                    )
                    FinRepeticion.FECHA -> {
                        val fecha = valor.hasta?.let(LocalDate::parse)
                        OutlinedButton({
                            val inicial = fecha ?: Fechas.hoy()
                            DatePickerDialog(
                                context, { _, a, m, d -> onCambiar(valor.copy(hasta = LocalDate(a, m + 1, d).toString())) },
                                inicial.year, inicial.month.number - 1, inicial.day,
                            ).show()
                        }, Modifier.fillMaxWidth()) { Text("Hasta: ${fecha?.let(Fechas::formatear) ?: "elegir"}") }
                    }
                }
                Text(
                    "Se registrará solo en cada fecha. Si la primera ya pasó, se añadirán también los anteriores.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SelectorFrecuencia(valor: Repeticion, obligatoria: Boolean, onCambiar: (Repeticion) -> Unit) {
    val noRepite = "No se repite"
    val textos = Frecuencia.entries.associateBy { textoFrecuencia(it, 1) }
    Selector(
        etiqueta = "Repetir",
        seleccion = valor.frecuencia?.let { textoFrecuencia(it, 1) } ?: noRepite,
        opciones = (if (obligatoria) emptyList() else listOf(noRepite)) + textos.keys,
        texto = { it },
        onElegir = { onCambiar(valor.copy(frecuencia = textos[it])) },
    )
}
