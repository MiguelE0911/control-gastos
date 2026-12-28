package com.miguel.gastos.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miguel.gastos.android.viewmodel.EstadoMovimientos
import com.miguel.gastos.android.viewmodel.MovimientosViewModel
import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.TipoMovimiento
import com.miguel.gastos.util.Dinero

@Composable
fun PantallaMovimientos(viewModel: MovimientosViewModel, barra: @Composable () -> Unit, onAbrir: (Long) -> Unit) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    Pantalla("Movimientos", viewModel, barraInferior = barra, agregar = "Agregar movimiento" to { onAbrir(0) }) { margen ->
        Column(Modifier.fillMaxSize().padding(margen)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { viewModel.cambiarMes(-1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Mes anterior")
                }
                Text(Fechas.mes(estado.periodo.desde), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { viewModel.cambiarMes(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Mes siguiente")
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Total("Ingresos", estado.totales.ingresos, estado.moneda, Modifier.weight(1f))
                Total("Gastos", estado.totales.gastos, estado.moneda, Modifier.weight(1f))
                Total("Balance", estado.totales.balance, estado.moneda, Modifier.weight(1f))
            }
            HorizontalDivider()
            if (estado.movimientos.isEmpty()) {
                Text("No hay movimientos en este mes.", Modifier.padding(16.dp))
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                items(estado.movimientos, key = { it.id }) { FilaMovimiento(it, estado, onAbrir) }
            }
        }
    }
}

@Composable
private fun Total(titulo: String, centavos: Long, moneda: String, modifier: Modifier) = Column(modifier) {
    Text(titulo, style = MaterialTheme.typography.labelMedium)
    Text(Dinero.formatear(centavos, moneda), style = MaterialTheme.typography.titleSmall)
}

@Composable
private fun FilaMovimiento(m: Movimiento, estado: EstadoMovimientos, onAbrir: (Long) -> Unit) {
    val cuenta = estado.cuentas[m.cuentaId]
    val esAjuste = m.tipo == TipoMovimiento.AJUSTE
    val titulo = when (m.tipo) {
        TipoMovimiento.TRANSFERENCIA -> "Transferencia"
        TipoMovimiento.AJUSTE -> "Ajuste de saldo"
        else -> m.categoriaId?.let(estado.categorias::get)?.let { nombreCompleto(it, estado.categorias) }.orEmpty()
    }
    val cuentas = listOfNotNull(cuenta?.nombre, m.cuentaDestinoId?.let { estado.cuentas[it]?.nombre }).joinToString(" → ")
    val centavos = if (m.tipo == TipoMovimiento.GASTO) -m.montoCentavos else m.montoCentavos
    ListItem(
        // Los ajustes se harán desde el detalle de cuenta; el formulario no los edita.
        modifier = if (esAjuste) Modifier else Modifier.clickable { onAbrir(m.id) },
        headlineContent = { Text(titulo) },
        supportingContent = { Text(listOfNotNull(Fechas.formatear(m.fecha), cuentas, m.nota).joinToString(" · ")) },
        trailingContent = {
            Text(
                Dinero.formatear(centavos, cuenta?.moneda ?: estado.moneda),
                style = MaterialTheme.typography.titleSmall,
                color = when (m.tipo) {
                    TipoMovimiento.GASTO -> MaterialTheme.colorScheme.error
                    TipoMovimiento.INGRESO -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        },
    )
}

/** Emoji y nombre, precedidos por la categoría principal si es una subcategoría. */
fun nombreCompleto(c: Categoria, todas: Map<Long, Categoria>): String {
    val propio = listOfNotNull(c.emoji, c.nombre).joinToString(" ")
    val padre = c.padreId?.let(todas::get) ?: return propio
    return listOfNotNull(padre.emoji, padre.nombre).joinToString(" ") + " / " + propio
}
