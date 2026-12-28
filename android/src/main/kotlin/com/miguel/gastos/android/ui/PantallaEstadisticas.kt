package com.miguel.gastos.android.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miguel.gastos.android.viewmodel.EstadisticasViewModel
import com.miguel.gastos.android.viewmodel.EstadoEstadisticas
import com.miguel.gastos.model.Categoria
import com.miguel.gastos.service.TotalCategoria
import com.miguel.gastos.service.TotalesMes
import com.miguel.gastos.service.tasaAhorro
import com.miguel.gastos.util.Dinero
import kotlinx.datetime.LocalDate

private enum class VistaEstadistica(val titulo: String) {
    MES("Mes"), PRESUPUESTOS("Presupuestos"), CATEGORIAS("Categorías"), EVOLUCION("Evolución"), ETIQUETAS("Etiquetas")
}

@Composable
fun PantallaEstadisticas(viewModel: EstadisticasViewModel) {
    val estadoActual by viewModel.estado.collectAsStateWithLifecycle()
    var vista by rememberSaveable { mutableStateOf(VistaEstadistica.MES) }

    Pantalla(
        "Estadísticas", viewModel,
        acciones = {
            val etiquetas = estadoActual?.etiquetas.orEmpty()
            if (etiquetas.isNotEmpty()) {
                MenuAcciones(
                    "Filtrar por etiqueta",
                    listOf("Todas las etiquetas" to { viewModel.filtrarEtiqueta(null) }) +
                        etiquetas.map { "#$it" to { viewModel.filtrarEtiqueta(it) } },
                )
            }
        },
    ) { margen ->
        val estado = estadoActual ?: return@Pantalla
        Column(Modifier.fillMaxSize().padding(margen)) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) { VistaEstadistica.entries.forEach { FilterChip(vista == it, { vista = it }, { Text(it.titulo) }) } }
            SelectorMes(estado.periodo.desde, viewModel::cambiarMes)
            // Las etiquetas se comparan entre sí y los presupuestos cuentan todo, así que ahí el filtro no se aplica.
            val filtrable = vista != VistaEstadistica.ETIQUETAS && vista != VistaEstadistica.PRESUPUESTOS
            if (estado.etiqueta != null && filtrable) {
                FilterChip(
                    true, { viewModel.filtrarEtiqueta(null) }, { Text("Solo #${estado.etiqueta}  ✕") },
                    Modifier.padding(horizontal = 16.dp),
                )
            }
            HorizontalDivider()
            AnimatedContent(vista, transitionSpec = { Animaciones.cambiarVista }, label = "estadística") { elegida ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (elegida) {
                        VistaEstadistica.MES -> VistaMes(estado)
                        VistaEstadistica.CATEGORIAS -> VistaCategorias(estado)
                        VistaEstadistica.EVOLUCION -> VistaEvolucion(estado)
                        VistaEstadistica.ETIQUETAS -> VistaEtiquetas(estado)
                        VistaEstadistica.PRESUPUESTOS -> VistaPresupuestos(estado, viewModel)
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------- Mes

@Composable
private fun VistaMes(estado: EstadoEstadisticas) {
    val d = estado.datos
    fun monto(centavos: Long) = Dinero.formatear(centavos, estado.moneda)
    val frente = if (d.enCurso) "frente al mes anterior a esta fecha" else "frente al mes anterior"

    Column {
        Text("Gastado", style = MaterialTheme.typography.labelLarge)
        Text(monto(d.totales.gastos), style = MaterialTheme.typography.displaySmall)
        Text(variacion(d.totales.gastos, d.anterior.gastos)?.let { "$it $frente" } ?: "Sin gastos comparables el mes anterior")
    }
    Fichas(
        Ficha("Gasto por día", monto(d.gastoDiario), if (d.enCurso) "Promedio hasta hoy" else "Promedio del mes"),
        d.proyeccion?.let { Ficha("Cierre estimado", monto(it), "Si sigues a este ritmo") }
            ?: Ficha("Balance", monto(d.totales.balance), "Ingresos menos gastos"),
    )
    Fichas(
        Ficha("Ingresos", monto(d.totales.ingresos), variacion(d.totales.ingresos, d.anterior.ingresos)?.let { "$it $frente" }.orEmpty()),
        Ficha("Ahorro", d.tasaAhorro?.let { "$it %" } ?: "—", when (d.tasaAhorro) {
            null -> "Sin ingresos este mes"
            in Int.MIN_VALUE..-1 -> "Gastaste más de lo que ingresó"
            else -> "De tus ingresos"
        }),
    )
    // El patrimonio no depende de etiquetas.
    if (estado.etiqueta == null) d.patrimonio.lastOrNull()?.takeIf { it.mes == estado.periodo.desde }?.let {
        Fichas(Ficha("Patrimonio", monto(it.centavos), if (d.enCurso) "Hoy" else "Al cierre del mes"))
    }
}

private class Ficha(val titulo: String, val valor: String, val detalle: String)

@Composable
private fun Fichas(vararg fichas: Ficha) = Row(
    Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    fichas.forEach {
        Card(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.padding(12.dp)) {
                Text(it.titulo, style = MaterialTheme.typography.labelLarge)
                Text(it.valor, style = MaterialTheme.typography.titleLarge)
                Text(it.detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** `▲ 12 %` o `▼ 5 %`; `null` si antes no había nada con qué comparar. */
private fun variacion(actual: Long, anterior: Long): String? {
    if (anterior <= 0) return null
    val cambio = (actual - anterior) * 100 / anterior
    return when {
        cambio > 0 -> "▲ $cambio %"
        cambio < 0 -> "▼ ${-cambio} %"
        else -> "Igual"
    }
}

// -------------------------------------------------------------------- Categorías

@Composable
private fun VistaCategorias(estado: EstadoEstadisticas) {
    var ingresos by rememberSaveable { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!ingresos, { ingresos = false }, { Text("Gastos") })
        FilterChip(ingresos, { ingresos = true }, { Text("Ingresos") })
    }
    val filas = if (ingresos) estado.datos.ingresos else estado.datos.gastos
    if (filas.isEmpty()) {
        Text("No hay movimientos en este mes.")
        return
    }
    val color = if (ingresos) ColoresGrafico.ingresos else ColoresGrafico.gastos
    val suma = filas.sumOf { it.total }
    // Las barras parten de la misma base y comparan con la mayor; el porcentaje es sobre el total.
    filas.forEach { FilaCategoria(it, filas.first().total, suma, color, estado) }
    Text(
        if (estado.datos.enCurso) "Toca una categoría para ver el detalle. Los meses anteriores se comparan hasta el mismo día."
        else "Toca una categoría para ver el detalle.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun FilaCategoria(fila: TotalCategoria, mayor: Long, suma: Long, color: Color, estado: EstadoEstadisticas) {
    var abierta by rememberSaveable(fila.id) { mutableStateOf(false) }
    fun monto(centavos: Long) = Dinero.formatear(centavos, estado.moneda)
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { abierta = !abierta }.padding(vertical = 4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(estado.categorias[fila.id].nombre(), Modifier.weight(1f))
            Text(porcentaje(fila.total, suma), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(monto(fila.total), style = MaterialTheme.typography.titleSmall)
        }
        Barra(fila.total.toFloat() / mayor, color)
        AnimatedVisibility(abierta) {
            Column(Modifier.padding(start = 12.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Dato("Mes anterior", monto(fila.mesAnterior), variacion(fila.total, fila.mesAnterior))
                fila.promedio?.let { Dato("Promedio de los meses previos", monto(it), variacion(fila.total, it)) }
                if (fila.desglose.any { it.first != fila.id }) {
                    Text("Subcategorías", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge)
                    fila.desglose.forEach { (id, total) ->
                        Dato(if (id == fila.id) "Sin subcategoría" else estado.categorias[id].nombre(), monto(total), porcentaje(total, fila.total))
                    }
                }
            }
        }
    }
}

private fun porcentaje(parte: Long, total: Long) = "${(parte * 100 + total / 2) / total} %"

private fun Categoria?.nombre() = this?.let { listOfNotNull(it.emoji, it.nombre).joinToString(" ") }.orEmpty()

@Composable
private fun Dato(titulo: String, valor: String, detalle: String?) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(titulo, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    detalle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    Text(valor, style = MaterialTheme.typography.bodyMedium)
}

/** Barra horizontal sobre una pista más clara del mismo color. */
@Composable
fun Barra(parte: Float, color: Color) = Box(
    Modifier.fillMaxWidth().padding(top = 4.dp).height(8.dp).clip(CircleShape).background(color.copy(alpha = 0.16f)),
) { Box(Modifier.fillMaxWidth(parte.coerceIn(0f, 1f)).height(8.dp).clip(CircleShape).background(color)) }

// -------------------------------------------------------------------- Evolución

@Composable
private fun VistaEvolucion(estado: EstadoEstadisticas) {
    val meses = estado.datos.evolucion
    var elegido by rememberSaveable(estado.periodo.claveMes) { mutableIntStateOf(meses.lastIndex) }
    val nombres = meses.map { Fechas.mes(it.mes).take(3) }
    val mes = meses.getOrElse(elegido) { meses.last() }
    val series = listOf(
        Serie("Ingresos", ColoresGrafico.ingresos, meses.map { it.totales.ingresos }),
        Serie("Gastos", ColoresGrafico.gastos, meses.map { it.totales.gastos }),
    )
    fun monto(centavos: Long) = Dinero.formatear(centavos, estado.moneda)

    Text("Ingresos y gastos", style = MaterialTheme.typography.titleMedium)
    Leyenda(series)
    GraficoColumnas(nombres, series, elegido, "Ingresos y gastos por mes. Las cifras están en la tabla de abajo.") { elegido = it }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(Fechas.mes(mes.mes), style = MaterialTheme.typography.titleSmall)
        Dato("Ingresos", monto(mes.totales.ingresos), null)
        Dato("Gastos", monto(mes.totales.gastos), null)
        Dato("Balance", monto(mes.totales.balance), mes.totales.tasaAhorro?.let { "Ahorro $it %" })
    }

    val patrimonio = estado.datos.patrimonio
    if (estado.etiqueta == null && patrimonio.isNotEmpty()) {
        val punto = elegido.coerceIn(patrimonio.indices)
        Text("Patrimonio", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
        Text("${Fechas.mes(patrimonio[punto].mes)}: ${monto(patrimonio[punto].centavos)}")
        GraficoLinea(
            nombres.take(patrimonio.size), patrimonio.map { it.centavos }, ColoresGrafico.ingresos, punto,
            "Patrimonio al cierre de cada mes. Las cifras están en la tabla de abajo.",
        ) { elegido = it }
    }

    Text("Mes a mes", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
    TablaMeses(meses, patrimonio.associate { it.mes to it.centavos }.takeIf { estado.etiqueta == null })
}

@Composable
private fun TablaMeses(meses: List<TotalesMes>, patrimonio: Map<LocalDate, Long>?) {
    @Composable
    fun Fila(celdas: List<String>, encabezado: Boolean = false) = Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        celdas.forEachIndexed { i, texto ->
            Text(
                texto, Modifier.weight(1f), textAlign = if (i == 0) TextAlign.Start else TextAlign.End, maxLines = 1,
                style = if (encabezado) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall,
            )
        }
    }
    Column {
        Fila(listOf("Mes", "Ingresos", "Gastos", "Balance") + listOfNotNull("Patrim.".takeIf { patrimonio != null }), true)
        meses.asReversed().forEach { m ->
            HorizontalDivider()
            Fila(
                listOf("${Fechas.mes(m.mes).take(3)} ${m.mes.year % 100}") +
                    listOf(m.totales.ingresos, m.totales.gastos, m.totales.balance).map(Dinero::aTexto) +
                    listOfNotNull(patrimonio?.let { it[m.mes]?.let(Dinero::aTexto) ?: "—" }),
            )
        }
    }
}

// -------------------------------------------------------------------- Etiquetas

@Composable
private fun VistaEtiquetas(estado: EstadoEstadisticas) {
    val filas = estado.datos.porEtiqueta
    if (filas.isEmpty()) {
        Text("No hay movimientos con etiqueta en este mes.")
        return
    }
    val mayor = filas.maxOf { maxOf(it.second.gastos, it.second.ingresos) }
    val conIngresos = filas.any { it.second.ingresos > 0 }
    if (conIngresos) Leyenda(
        listOf(Serie("Gastos", ColoresGrafico.gastos, emptyList()), Serie("Ingresos", ColoresGrafico.ingresos, emptyList())),
    )
    filas.forEach { (etiqueta, totales) ->
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text("#$etiqueta")
            if (totales.gastos > 0) {
                Dato("Gastos", Dinero.formatear(totales.gastos, estado.moneda), null)
                Barra(totales.gastos.toFloat() / mayor, ColoresGrafico.gastos)
            }
            if (totales.ingresos > 0) {
                Dato("Ingresos", Dinero.formatear(totales.ingresos, estado.moneda), null)
                Barra(totales.ingresos.toFloat() / mayor, ColoresGrafico.ingresos)
            }
        }
    }
}
