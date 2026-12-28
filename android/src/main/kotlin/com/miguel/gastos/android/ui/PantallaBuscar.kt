package com.miguel.gastos.android.ui

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miguel.gastos.android.viewmodel.BuscarViewModel
import com.miguel.gastos.android.viewmodel.EstadoBuscar
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.TipoMovimiento
import com.miguel.gastos.service.FiltroMovimientos
import com.miguel.gastos.util.Dinero
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

@Composable
fun PantallaBuscar(viewModel: BuscarViewModel, onAbrir: (Movimiento) -> Unit, onVolver: () -> Unit) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val filtro by viewModel.filtro.collectAsStateWithLifecycle()
    var verFiltros by rememberSaveable { mutableStateOf(false) }

    Pantalla("Buscar", viewModel, onVolver = onVolver) { margen ->
        Column(Modifier.fillMaxSize().padding(margen)) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    filtro.texto, { texto -> viewModel.filtrar { it.copy(texto = texto) } }, Modifier.fillMaxWidth(),
                    label = { Text("Nota, categoría, cuenta, etiqueta…") },
                    singleLine = true,
                    trailingIcon = {
                        if (filtro.texto.isNotEmpty()) {
                            IconButton({ viewModel.filtrar { it.copy(texto = "") } }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Borrar texto")
                            }
                        }
                    },
                )
                AnimatedVisibility(verFiltros) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Filtros(filtro, estado, viewModel::filtrar) }
                }
                Row {
                    TextButton({ verFiltros = !verFiltros }) { Text(if (verFiltros) "Ocultar filtros" else "Más filtros") }
                    if (!filtro.vacio) TextButton({ viewModel.filtrar { FiltroMovimientos() } }) { Text("Limpiar") }
                }
            }
            if (!filtro.vacio) Text(
                resumen(estado), Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelLarge,
            )
            HorizontalDivider()
            ListaPorDia(
                estado.resultados,
                vacio = if (filtro.vacio) "Escribe algo o elige un filtro." else "No hay movimientos que coincidan.",
                tituloDia = { "${Fechas.dia(it)} · ${Fechas.mes(it)}" },
            ) { FilaMovimiento(it, estado.cuentas, estado.categorias) { onAbrir(it) } }
        }
    }
}

/** Cantidad de resultados y sus gastos e ingresos, por moneda. */
private fun resumen(estado: EstadoBuscar): String {
    fun suma(tipo: TipoMovimiento, nombre: String) = estado.resultados
        .filter { it.tipo == tipo }
        .groupBy { estado.cuentas[it.cuentaId]?.moneda.orEmpty() }
        .map { (moneda, lista) -> "$nombre ${Dinero.formatear(lista.sumOf { it.montoCentavos }, moneda)}" }
    val cantidad = "${estado.resultados.size} " + if (estado.resultados.size == 1) "movimiento" else "movimientos"
    return (listOf(cantidad) + suma(TipoMovimiento.GASTO, "Gastos") + suma(TipoMovimiento.INGRESO, "Ingresos"))
        .joinToString(" · ")
}

@Composable
private fun Filtros(
    filtro: FiltroMovimientos,
    estado: EstadoBuscar,
    onFiltrar: ((FiltroMovimientos) -> FiltroMovimientos) -> Unit,
) {
    Selector(
        "Cuenta", estado.cuentas[filtro.cuentaId], estado.cuentas.values.toList(), { it.nombre },
        { cuenta -> onFiltrar { it.copy(cuentaId = cuenta.id) } },
        accion = "Todas las cuentas" to { onFiltrar { it.copy(cuentaId = null) } },
    )
    Selector(
        "Categoría", estado.categorias[filtro.categoriaId],
        estado.categorias.values.sortedBy { nombreCompleto(it, estado.categorias).lowercase() },
        { nombreCompleto(it, estado.categorias) },
        { categoria -> onFiltrar { it.copy(categoriaId = categoria.id) } },
        accion = "Todas las categorías" to { onFiltrar { it.copy(categoriaId = null) } },
    )
    if (estado.etiquetas.isNotEmpty()) {
        Selector(
            "Etiqueta", filtro.etiqueta, estado.etiquetas, { it },
            { etiqueta -> onFiltrar { it.copy(etiqueta = etiqueta) } },
            accion = "Todas las etiquetas" to { onFiltrar { it.copy(etiqueta = null) } },
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BotonFecha("Desde", filtro.desde, Modifier.weight(1f)) { fecha -> onFiltrar { it.copy(desde = fecha) } }
        BotonFecha("Hasta", filtro.hasta, Modifier.weight(1f)) { fecha -> onFiltrar { it.copy(hasta = fecha) } }
    }
}

@Composable
private fun BotonFecha(titulo: String, fecha: LocalDate?, modifier: Modifier, onElegir: (LocalDate) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(
        onClick = {
            val inicial = fecha ?: Fechas.hoy()
            DatePickerDialog(
                context, { _, anio, mes, dia -> onElegir(LocalDate(anio, mes + 1, dia)) },
                inicial.year, inicial.month.number - 1, inicial.day,
            ).show()
        },
        modifier = modifier,
    ) { Text("$titulo: ${fecha?.let(Fechas::formatear) ?: "—"}", maxLines = 1) }
}
