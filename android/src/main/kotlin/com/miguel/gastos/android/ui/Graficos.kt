package com.miguel.gastos.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miguel.gastos.service.EscalaGrafico

/**
 * Colores de los gráficos. Son fijos y no siguen el acento: están comprobados para distinguirse con daltonismo sobre los
 * fondos claro y oscuro de la app.
 */
object ColoresGrafico {
    val ingresos: Color @Composable get() = if (oscuro) Color(0xFF338CED) else Color(0xFF257DE0)
    val gastos: Color @Composable get() = if (oscuro) Color(0xFFE76624) else Color(0xFFF47230)
    private val oscuro: Boolean @Composable get() = MaterialTheme.colorScheme.surface.luminance() < 0.5f
}

class Serie(val nombre: String, val color: Color, val valores: List<Long>)

@Composable
fun Leyenda(series: List<Serie>) = Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    series.forEach {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(it.color, RoundedCornerShape(2.dp)))
            Text(it.nombre, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Columnas agrupadas. Al tocar una franja se elige su índice. */
@Composable
fun GraficoColumnas(etiquetas: List<String>, series: List<Serie>, elegido: Int, descripcion: String, onElegir: (Int) -> Unit) =
    Grafico(etiquetas, series.flatMap { it.valores }, elegido, descripcion, onElegir) { plano ->
        val separacion = 2.dp.toPx()
        val ancho = minOf(24.dp.toPx(), (plano.franja * 0.72f - separacion * (series.size - 1)) / series.size)
        val grupo = ancho * series.size + separacion * (series.size - 1)
        etiquetas.indices.forEach { i ->
            series.forEachIndexed { s, serie ->
                val x = plano.centro(i) - grupo / 2 + s * (ancho + separacion)
                columna(x, ancho, plano.y(0), plano.y(serie.valores[i]), serie.color)
            }
        }
    }

/** Línea de una sola serie con el punto elegido marcado. */
@Composable
fun GraficoLinea(etiquetas: List<String>, valores: List<Long>, color: Color, elegido: Int, descripcion: String, onElegir: (Int) -> Unit) {
    val fondo = MaterialTheme.colorScheme.surface
    Grafico(etiquetas, valores, elegido, descripcion, onElegir) { plano ->
        val puntos = valores.mapIndexed { i, v -> Offset(plano.centro(i), plano.y(v)) }
        val linea = Path().apply { puntos.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        val area = Path().apply {
            addPath(linea)
            lineTo(puntos.last().x, plano.y(0))
            lineTo(puntos.first().x, plano.y(0))
            close()
        }
        drawPath(area, color.copy(alpha = 0.1f))
        drawPath(linea, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        puntos.getOrNull(elegido)?.let {
            drawCircle(fondo, 7.dp.toPx(), it)
            drawCircle(color, 5.dp.toPx(), it)
        }
    }
}

/** Zona de dibujo, ya sin los márgenes de los ejes. */
private class Plano(val izquierda: Float, val franja: Float, private val alto: Float, private val marcas: List<Long>) {
    fun centro(i: Int) = izquierda + franja * (i + 0.5f)
    fun y(valor: Long): Float {
        val rango = (marcas.last() - marcas.first()).toDouble()
        return (alto * (marcas.last() - valor) / rango).toFloat() + MARGEN_SUPERIOR
    }
    companion object { const val MARGEN_SUPERIOR = 16f }
}

@Composable
private fun Grafico(
    etiquetas: List<String>,
    valores: List<Long>,
    elegido: Int,
    descripcion: String,
    onElegir: (Int) -> Unit,
    dibujar: DrawScope.(Plano) -> Unit,
) {
    if (etiquetas.isEmpty()) return
    val medidor = rememberTextMeasurer()
    val colores = MaterialTheme.colorScheme
    val texto = TextStyle(fontSize = 10.sp, color = colores.onSurfaceVariant)
    val alElegir by rememberUpdatedState(onElegir)
    val marcas = EscalaGrafico.marcas(valores)
    val nombres = marcas.map(EscalaGrafico::corto)
    val margen = nombres.maxOf { medidor.measure(it, texto).size.width }

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(180.dp)
            // Se toca la franja completa del mes, no solo la marca.
            .pointerInput(etiquetas.size, margen) {
                val izquierda = margen + 8.dp.toPx()
                detectTapGestures {
                    val i = ((it.x - izquierda) / ((size.width - izquierda) / etiquetas.size)).toInt()
                    alElegir(i.coerceIn(etiquetas.indices))
                }
            }
            .semantics { contentDescription = descripcion },
    ) {
        val izquierda = margen + 8.dp.toPx()
        val altoTexto = medidor.measure("0", texto).size.height
        val alto = size.height - altoTexto - 6.dp.toPx() - Plano.MARGEN_SUPERIOR
        val plano = Plano(izquierda, (size.width - izquierda) / etiquetas.size, alto, marcas)

        if (elegido in etiquetas.indices) {
            drawRoundRect(
                colores.surfaceContainerHigh, Offset(plano.centro(elegido) - plano.franja / 2, 0f),
                Size(plano.franja, size.height), CornerRadius(6.dp.toPx()),
            )
        }
        marcas.forEachIndexed { i, marca ->
            val y = plano.y(marca)
            drawLine(if (marca == 0L) colores.outline else colores.outlineVariant, Offset(izquierda, y), Offset(size.width, y), 1f)
            val medida = medidor.measure(nombres[i], texto)
            drawText(medida, topLeft = Offset((margen - medida.size.width).toFloat(), y - medida.size.height / 2f))
        }
        dibujar(plano)
        etiquetasInferiores(medidor, texto, etiquetas, plano)
    }
}

/** Si no caben todas, muestra una de cada dos o tres, contando desde la última. */
private fun DrawScope.etiquetasInferiores(medidor: TextMeasurer, estilo: TextStyle, etiquetas: List<String>, plano: Plano) {
    val medidas = etiquetas.map { medidor.measure(it, estilo) }
    val salto = (1..etiquetas.size).first { medidas.maxOf { m -> m.size.width } + 4.dp.toPx() <= plano.franja * it || it == etiquetas.size }
    medidas.forEachIndexed { i, medida ->
        if ((etiquetas.lastIndex - i) % salto == 0) {
            drawText(medida, topLeft = Offset(plano.centro(i) - medida.size.width / 2f, size.height - medida.size.height))
        }
    }
}

/** Columna desde la línea base, redondeada solo en el extremo del dato. */
private fun DrawScope.columna(x: Float, ancho: Float, base: Float, extremo: Float, color: Color) {
    if (base == extremo) return
    val radio = CornerRadius(minOf(4.dp.toPx(), ancho / 2, kotlin.math.abs(base - extremo)))
    val haciaArriba = extremo < base
    val forma = RoundRect(
        Rect(x, minOf(base, extremo), x + ancho, maxOf(base, extremo)),
        topLeft = if (haciaArriba) radio else CornerRadius.Zero,
        topRight = if (haciaArriba) radio else CornerRadius.Zero,
        bottomRight = if (haciaArriba) CornerRadius.Zero else radio,
        bottomLeft = if (haciaArriba) CornerRadius.Zero else radio,
    )
    drawPath(Path().apply { addRoundRect(forma) }, color)
}
