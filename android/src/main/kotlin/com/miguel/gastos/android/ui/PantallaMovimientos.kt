package com.miguel.gastos.android.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miguel.gastos.android.viewmodel.EstadoMovimientos
import com.miguel.gastos.android.viewmodel.MovimientosViewModel
import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.TipoMovimiento
import com.miguel.gastos.service.Totales
import com.miguel.gastos.util.Dinero
import kotlinx.datetime.LocalDate

private enum class Vista(val titulo: String) { DIARIO("Diario"), CALENDARIO("Calendario"), RESUMEN("Resumen") }

/** [onNuevo] recibe el día elegido en el calendario, o `null`. */
@Composable
fun PantallaMovimientos(
    viewModel: MovimientosViewModel,
    onNuevo: (LocalDate?) -> Unit,
    onBuscar: () -> Unit,
    onAbrir: (Movimiento) -> Unit,
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    var vista by rememberSaveable { mutableStateOf(Vista.DIARIO) }
    var diaTexto by rememberSaveable { mutableStateOf<String?>(null) }
    val periodo = estado.periodo
    val dia = diaTexto?.let(LocalDate::parse)
        ?.takeIf { vista == Vista.CALENDARIO && it in periodo.desde..periodo.hasta }

    Pantalla(
        "Movimientos", viewModel,
        agregar = "Agregar movimiento" to { onNuevo(dia) },
        acciones = {
            IconButton(onClick = onBuscar) { Icon(Icons.Filled.Search, contentDescription = "Buscar movimientos") }
        },
    ) { margen ->
        Column(Modifier.fillMaxSize().padding(margen)) {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Vista.entries.forEach { FilterChip(vista == it, { vista = it }, { Text(it.titulo) }) }
            }
            SelectorMes(periodo.desde, viewModel::cambiarMes)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Total("Ingresos", estado.totales.ingresos, estado.moneda, Modifier.weight(1f))
                Total("Gastos", estado.totales.gastos, estado.moneda, Modifier.weight(1f))
                Total("Balance", estado.totales.balance, estado.moneda, Modifier.weight(1f))
            }
            HorizontalDivider()
            // Sin datos leídos todavía no se afirma que el mes esté vacío.
            if (estado.cargado) AnimatedContent(
                vista, transitionSpec = { Animaciones.cambiarVista }, label = "vista",
            ) { elegida ->
                Column(Modifier.fillMaxSize()) {
                    when (elegida) {
                        Vista.DIARIO -> ListaPorDia(
                            estado.movimientos, "No hay movimientos en este mes.", estado.porDia, estado.moneda,
                        ) { FilaMovimiento(it, estado.cuentas, estado.categorias) { onAbrir(it) } }

                        Vista.CALENDARIO -> {
                            Calendario(estado, dia) { diaTexto = if (it == dia) null else it.toString() }
                            ListaPorDia(
                                estado.movimientos.filter { it.fecha == dia },
                                if (dia == null) "Toca un día para ver sus movimientos." else "No hay movimientos en este día.",
                                estado.porDia, estado.moneda,
                            ) { FilaMovimiento(it, estado.cuentas, estado.categorias) { onAbrir(it) } }
                        }

                        Vista.RESUMEN -> ResumenMensual(estado)
                    }
                }
            }
        }
    }
}

@Composable
fun SelectorMes(mes: LocalDate, onCambiar: (Int) -> Unit) = Row(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
) {
    IconButton(onClick = { onCambiar(-1) }) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Mes anterior")
    }
    Text(Fechas.mes(mes), style = MaterialTheme.typography.titleMedium)
    IconButton(onClick = { onCambiar(1) }) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Mes siguiente")
    }
}

@Composable
private fun Total(titulo: String, centavos: Long, moneda: String, modifier: Modifier) = Column(modifier) {
    Text(titulo, style = MaterialTheme.typography.labelMedium)
    Text(Dinero.formatear(centavos, moneda), style = MaterialTheme.typography.titleSmall)
}

/** Movimientos, ya ordenados por fecha, bajo un encabezado por día con sus [totales] si se indican. */
@Composable
fun ListaPorDia(
    movimientos: List<Movimiento>,
    vacio: String,
    totales: Map<LocalDate, Totales> = emptyMap(),
    moneda: String = "",
    tituloDia: (LocalDate) -> String = Fechas::dia,
    fila: @Composable (Movimiento) -> Unit,
) {
    if (movimientos.isEmpty()) {
        Text(vacio, Modifier.padding(16.dp))
        return
    }
    val porDia = remember(movimientos) { movimientos.groupBy { it.fecha } }
    LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
        porDia.forEach { (fecha, delDia) ->
            stickyHeader(key = fecha.toString(), contentType = "dia") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(tituloDia(fecha), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    totales[fecha]?.let {
                        if (it.ingresos > 0) Importe(it.ingresos, moneda, TipoMovimiento.INGRESO)
                        if (it.gastos > 0) Importe(-it.gastos, moneda, TipoMovimiento.GASTO)
                    }
                }
            }
            items(delDia, key = { it.id }, contentType = { "movimiento" }) { fila(it) }
        }
    }
}

@Composable
private fun Importe(centavos: Long, moneda: String, tipo: TipoMovimiento) = Text(
    Dinero.formatear(centavos, moneda),
    style = MaterialTheme.typography.titleSmall,
    color = when (tipo) {
        TipoMovimiento.GASTO -> MaterialTheme.colorScheme.error
        TipoMovimiento.INGRESO -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    },
)

/** [desdeCuenta] muestra las transferencias con signo, según entren o salgan de esa cuenta. */
@Composable
fun FilaMovimiento(
    m: Movimiento,
    cuentas: Map<Long, Cuenta>,
    categorias: Map<Long, Categoria>,
    desdeCuenta: Long? = null,
    onAbrir: () -> Unit,
) {
    val cuenta = cuentas[m.cuentaId]
    val titulo = when (m.tipo) {
        TipoMovimiento.TRANSFERENCIA -> "Transferencia"
        TipoMovimiento.AJUSTE -> "Ajuste de saldo"
        else -> m.categoriaId?.let(categorias::get)?.let { nombreCompleto(it, categorias) }.orEmpty()
    }
    val nombres = listOfNotNull(cuenta?.nombre, m.cuentaDestinoId?.let { cuentas[it]?.nombre }).joinToString(" → ")
    val sale = m.tipo == TipoMovimiento.GASTO || m.tipo == TipoMovimiento.TRANSFERENCIA && desdeCuenta == m.cuentaId
    ListItem(
        modifier = Modifier.clickable(onClick = onAbrir),
        headlineContent = { Text(titulo) },
        supportingContent = {
            Text(
                listOfNotNull(nombres, m.nota, m.etiqueta?.let { "#$it" }, "↻".takeIf { m.recurrenteId != null }).joinToString(" · "),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Importe(if (sale) -m.montoCentavos else m.montoCentavos, cuenta?.moneda.orEmpty(), m.tipo)
        },
    )
}

@Composable
private fun Calendario(estado: EstadoMovimientos, elegido: LocalDate?, onElegir: (LocalDate) -> Unit) {
    val hoy = Fechas.hoy()
    Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row {
            listOf("L", "M", "X", "J", "V", "S", "D").forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
            }
        }
        estado.periodo.semanas().forEach { semana ->
            Row {
                semana.forEach { dia ->
                    if (dia == null) Spacer(Modifier.weight(1f))
                    else Celda(dia, estado.porDia[dia], dia == hoy, dia == elegido, Modifier.weight(1f)) { onElegir(dia) }
                }
            }
        }
        HorizontalDivider(Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Celda(dia: LocalDate, totales: Totales?, esHoy: Boolean, elegida: Boolean, modifier: Modifier, onElegir: () -> Unit) {
    val colores = MaterialTheme.colorScheme
    Column(
        modifier
            .padding(1.dp)
            .clip(MaterialTheme.shapes.small)
            .background(if (elegida) colores.secondaryContainer else colores.surface)
            .clickable(onClick = onElegir)
            .heightIn(min = 48.dp)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            dia.day.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = if (esHoy) colores.primary else colores.onSurface,
            fontWeight = if (esHoy) FontWeight.Bold else null,
        )
        if (totales != null) {
            if (totales.ingresos > 0) ImporteCelda(totales.ingresos, colores.primary)
            if (totales.gastos > 0) ImporteCelda(totales.gastos, colores.error)
        }
    }
}

@Composable
private fun ImporteCelda(centavos: Long, color: Color) =
    // Sin decimales a partir de 100, para que quepa en la celda.
    Text(
        Dinero.aTexto(centavos).let { if (centavos >= 10_000) it.dropLast(3) else it },
        color = color, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1,
    )

@Composable
private fun ResumenMensual(estado: EstadoMovimientos) = LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
    fun seccion(titulo: String, totales: Map<Long, Long>) {
        val suma = totales.values.sum()
        item { Text(titulo, Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp), style = MaterialTheme.typography.titleMedium) }
        if (suma == 0L) item { Text("Sin movimientos.", Modifier.padding(horizontal = 16.dp)) }
        else items(totales.toList()) { (id, total) ->
            val parte = total.toFloat() / suma
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(estado.categorias[id]?.let { nombreCompleto(it, estado.categorias) }.orEmpty(), Modifier.weight(1f))
                    Text("%.0f %%".format(parte * 100), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Dinero.formatear(total, estado.moneda), style = MaterialTheme.typography.titleSmall)
                }
                LinearProgressIndicator({ parte }, Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
    }
    seccion("Gastos por categoría", estado.gastosPorCategoria)
    seccion("Ingresos por categoría", estado.ingresosPorCategoria)
}

/** Emoji y nombre, precedidos por la categoría principal si es una subcategoría. */
fun nombreCompleto(c: Categoria, todas: Map<Long, Categoria>): String {
    val propio = listOfNotNull(c.emoji, c.nombre).joinToString(" ")
    val padre = c.padreId?.let(todas::get) ?: return propio
    return listOfNotNull(padre.emoji, padre.nombre).joinToString(" ") + " / " + propio
}
