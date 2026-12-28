package com.miguel.gastos.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.miguel.gastos.android.viewmodel.EstadisticasViewModel
import com.miguel.gastos.android.viewmodel.EstadoEstadisticas
import com.miguel.gastos.service.AvancePresupuesto
import com.miguel.gastos.service.NivelPresupuesto
import com.miguel.gastos.util.Dinero

private const val TODO_EL_GASTO = "Todo el gasto"

@Composable
fun VistaPresupuestos(estado: EstadoEstadisticas, viewModel: EstadisticasViewModel) {
    var creando by rememberSaveable { mutableStateOf(false) }
    var enEdicion by remember { mutableStateOf<AvancePresupuesto?>(null) }

    fun nombre(id: Long?) = id?.let(estado.categorias::get)?.let { nombreCompleto(it, estado.categorias) } ?: TODO_EL_GASTO

    if (estado.presupuestos.isEmpty()) Text("Fija un límite mensual para una categoría o para todo tu gasto, y verás cuánto te queda.")
    estado.presupuestos.forEach { avance ->
        TarjetaPresupuesto(nombre(avance.presupuesto.categoriaId), avance, estado.moneda) { enEdicion = avance }
    }
    val usadas = estado.presupuestos.map { it.presupuesto.categoriaId }.toSet()
    val libres = (listOf(null) + estado.presupuestables.map { it.id }).filter { it !in usadas }
    if (libres.isNotEmpty()) OutlinedButton({ creando = true }, Modifier.fillMaxWidth()) { Text("Agregar presupuesto") }

    if (creando) {
        DialogoPresupuesto(
            titulo = "Nuevo presupuesto", mes = Fechas.mes(estado.periodo.desde), opciones = libres, nombre = ::nombre,
            onGuardar = viewModel::definirPresupuesto, onCerrar = { creando = false },
        )
    }
    enEdicion?.let { avance ->
        val categoria = avance.presupuesto.categoriaId
        DialogoPresupuesto(
            titulo = nombre(categoria), mes = Fechas.mes(estado.periodo.desde), opciones = listOf(categoria), nombre = ::nombre,
            inicial = Dinero.aTexto(avance.presupuesto.montoCentavos),
            onGuardar = viewModel::definirPresupuesto, onCerrar = { enEdicion = null },
            onQuitar = { viewModel.quitarPresupuesto(categoria) },
        )
    }
}

@Composable
private fun TarjetaPresupuesto(nombre: String, avance: AvancePresupuesto, moneda: String, onEditar: () -> Unit) {
    // Aviso y exceso llevan siempre icono y texto; el color solo los refuerza.
    val (color, aviso) = when (avance.nivel) {
        NivelPresupuesto.NORMAL -> MaterialTheme.colorScheme.primary to null
        NivelPresupuesto.AVISO -> Color(0xFFFBB315) to "Cerca del límite"
        NivelPresupuesto.EXCEDIDO -> Color(0xFFDC3C3D) to "Límite superado"
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = onEditar)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(nombre, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text("${avance.porcentaje} %")
            }
            Barra(avance.porcentaje / 100f, color)
            Text(
                "${Dinero.formatear(avance.gastado, moneda)} de ${Dinero.formatear(avance.presupuesto.montoCentavos, moneda)}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                if (avance.restante >= 0) "Te quedan ${Dinero.formatear(avance.restante, moneda)}"
                else "Te pasaste por ${Dinero.formatear(-avance.restante, moneda)}",
                style = MaterialTheme.typography.bodyMedium,
            )
            aviso?.let {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = color)
                    Text(it, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun DialogoPresupuesto(
    titulo: String,
    mes: String,
    opciones: List<Long?>,
    nombre: (Long?) -> String,
    onGuardar: (Long?, Long) -> Unit,
    onCerrar: () -> Unit,
    inicial: String = "",
    onQuitar: (() -> Unit)? = null,
) {
    var elegida by rememberSaveable { mutableStateOf(opciones.first()) }
    var texto by rememberSaveable { mutableStateOf(inicial) }
    val centavos = Dinero.parsear(texto)?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text(titulo) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Un índice en lugar del id, porque "todo el gasto" no tiene.
                if (opciones.size > 1) Selector(
                    "Se aplica a", opciones.indexOf(elegida), opciones.indices.toList(), { nombre(opciones[it]) },
                    { elegida = opciones[it] },
                )
                OutlinedTextField(
                    texto, { texto = it }, label = { Text("Límite mensual") }, singleLine = true,
                    isError = texto.isNotEmpty() && centavos == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Text("Se aplica desde $mes hasta que lo cambies. Los meses anteriores no se modifican.")
                if (onQuitar != null) TextButton({ onQuitar(); onCerrar() }) { Text("Quitar presupuesto") }
            }
        },
        confirmButton = {
            TextButton({ centavos?.let { onGuardar(elegida, it) }; onCerrar() }, enabled = centavos != null) { Text("Guardar") }
        },
        dismissButton = { TextButton(onCerrar) { Text("Cancelar") } },
    )
}
