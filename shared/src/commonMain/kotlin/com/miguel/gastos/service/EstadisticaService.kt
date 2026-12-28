package com.miguel.gastos.service

import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.model.TipoCategoria
import com.miguel.gastos.model.TipoMovimiento
import kotlinx.datetime.LocalDate

/** Total de una categoría principal en el mes y su comparación con meses anteriores. */
data class TotalCategoria(
    val id: Long,
    val total: Long,
    /** Total por subcategoría, de mayor a menor. La propia [id] aparece si tiene movimientos directos. */
    val desglose: List<Pair<Long, Long>>,
    val mesAnterior: Long,
    /** Promedio de hasta 3 meses anteriores; `null` si no hay historial previo. */
    val promedio: Long?,
)

data class TotalesMes(val mes: LocalDate, val totales: Totales)

data class PatrimonioMes(val mes: LocalDate, val centavos: Long)

data class Estadisticas(
    val periodo: Periodo,
    /** Mes en curso: las comparaciones usan los meses anteriores solo hasta el mismo día. */
    val enCurso: Boolean,
    val totales: Totales,
    val anterior: Totales,
    val gastos: List<TotalCategoria>,
    val ingresos: List<TotalCategoria>,
    /** Hasta 12 meses que terminan en el elegido, sin los vacíos anteriores al primer movimiento. */
    val evolucion: List<TotalesMes>,
    val patrimonio: List<PatrimonioMes>,
    val porEtiqueta: List<Pair<String, Totales>>,
    val gastoDiario: Long,
    /** Gasto estimado al cierre del mes en curso, al ritmo actual; `null` en otros meses. */
    val proyeccion: Long?,
) {
    /** Porcentaje de los ingresos que no se gastó; `null` sin ingresos. */
    val tasaAhorro: Int? get() = totales.tasaAhorro
}

val Totales.tasaAhorro: Int? get() = if (ingresos > 0) (balance * 100 / ingresos).toInt() else null

/** Estadísticas de un mes y su contexto. Las sumas se hacen en SQL. */
class EstadisticaService(private val db: GastosDatabase) {

    private val consultas = db.estadisticaQueries

    /** Con [etiqueta] solo cuenta sus movimientos; el patrimonio y [Estadisticas.porEtiqueta] no se filtran. */
    fun analizar(periodo: Periodo, hoy: LocalDate, moneda: String, etiqueta: String? = null): Estadisticas =
        db.transactionWithResult {
            val enCurso = hoy in periodo.desde..periodo.hasta
            val meses = (MESES - 1 downTo 0).map { periodo.desplazarMeses(-it) }
            val filas = filas(meses.first().desde, periodo.hasta, "31", moneda, etiqueta)
            val comparables = if (!enCurso) filas else
                filas(periodo.desplazarMeses(-MESES_PROMEDIO).desde, periodo.hasta, dosCifras(hoy.day), moneda, etiqueta)

            val primera = consultas.primeraFecha().executeAsOneOrNull()?.fecha?.let(LocalDate::parse) ?: periodo.desde
            val conHistorial = meses.filter { it.hasta >= primera }.ifEmpty { listOf(periodo) }
            // Siempre un mínimo de meses, para que el gráfico no quede en una sola columna.
            val visibles = meses.takeLast(maxOf(conHistorial.size, MESES_MINIMOS))
            val previos = conHistorial.filter { it.desde < periodo.desde }.takeLast(MESES_PROMEDIO).map { it.claveMes }

            val actual = totales(filas, periodo.claveMes)
            val gastado = if (enCurso) gastadoHasta(periodo.desde, hoy, moneda, etiqueta) else actual.gastos
            val transcurridos = if (enCurso) hoy.day else periodo.hasta.day
            Estadisticas(
                periodo = periodo,
                enCurso = enCurso,
                totales = actual,
                anterior = totales(comparables, periodo.desplazarMeses(-1).claveMes),
                gastos = categorias(filas, comparables, TipoCategoria.GASTO, periodo, previos),
                ingresos = categorias(filas, comparables, TipoCategoria.INGRESO, periodo, previos),
                evolucion = visibles.map { TotalesMes(it.desde, totales(filas, it.claveMes)) },
                patrimonio = patrimonio(visibles, hoy, moneda),
                porEtiqueta = etiquetas(periodo, moneda),
                gastoDiario = gastado / transcurridos,
                // Nunca menos que lo ya registrado, que puede incluir gastos con fecha futura.
                proyeccion = if (enCurso) maxOf(gastado * periodo.hasta.day / transcurridos, actual.gastos) else null,
            )
        }

    private class Fila(val mes: String, val tipo: String, val categoriaId: Long, val raizId: Long, val total: Long)

    private fun filas(desde: LocalDate, hasta: LocalDate, diaMaximo: String, moneda: String, etiqueta: String?) =
        consultas.porMesYCategoria(desde.toString(), hasta.toString(), diaMaximo, moneda, etiqueta)
            .executeAsList().map { Fila(it.mes, it.tipo, it.categoria_id, it.raiz_id, it.total) }

    private fun gastadoHasta(desde: LocalDate, hoy: LocalDate, moneda: String, etiqueta: String?): Long =
        filas(desde, hoy, "31", moneda, etiqueta).filter { it.tipo == TipoMovimiento.GASTO.name }.sumOf { it.total }

    private fun totales(filas: List<Fila>, mes: String): Totales {
        fun suma(tipo: TipoMovimiento) = filas.filter { it.mes == mes && it.tipo == tipo.name }.sumOf { it.total }
        return Totales(suma(TipoMovimiento.INGRESO), suma(TipoMovimiento.GASTO))
    }

    private fun categorias(
        filas: List<Fila>,
        comparables: List<Fila>,
        tipo: TipoCategoria,
        periodo: Periodo,
        previos: List<String>,
    ): List<TotalCategoria> {
        val anterior = periodo.desplazarMeses(-1).claveMes
        val otras = comparables.filter { it.tipo == tipo.name }.groupBy { it.raizId }
        return filas.filter { it.tipo == tipo.name && it.mes == periodo.claveMes }
            .groupBy { it.raizId }
            .map { (raiz, propias) ->
                val historial = otras[raiz].orEmpty()
                TotalCategoria(
                    id = raiz,
                    total = propias.sumOf { it.total },
                    desglose = propias.map { it.categoriaId to it.total }.sortedByDescending { it.second },
                    mesAnterior = historial.filter { it.mes == anterior }.sumOf { it.total },
                    promedio = if (previos.isEmpty()) null
                    else historial.filter { it.mes in previos }.sumOf { it.total } / previos.size,
                )
            }
            .sortedByDescending { it.total }
    }

    private fun patrimonio(meses: List<Periodo>, hoy: LocalDate, moneda: String): List<PatrimonioMes> {
        val inicial = db.cuentaQueries.listar().executeAsList()
            .filter { it.archivada == 0L && it.incluir_en_total == 1L && it.moneda == moneda }
            .sumOf { it.saldo_inicial_centavos }
        val cambios = mutableMapOf<String, Long>()
        consultas.cambioPorMes(moneda, hoy.toString()).executeAsList()
            .forEach { cambios[it.mes] = (cambios[it.mes] ?: 0) + it.cambio }
        consultas.recibidoPorMes(moneda, hoy.toString()).executeAsList()
            .forEach { cambios[it.mes] = (cambios[it.mes] ?: 0) + it.cambio }
        return meses.filter { it.desde <= hoy }.map { mes ->
            PatrimonioMes(mes.desde, inicial + cambios.filterKeys { it <= mes.claveMes }.values.sum())
        }
    }

    private fun etiquetas(periodo: Periodo, moneda: String): List<Pair<String, Totales>> =
        consultas.porEtiqueta(periodo.desde.toString(), periodo.hasta.toString(), moneda).executeAsList()
            .groupBy { it.etiqueta.orEmpty() }
            .map { (etiqueta, filas) ->
                fun suma(tipo: TipoMovimiento) = filas.filter { it.tipo == tipo.name }.sumOf { it.total }
                etiqueta to Totales(suma(TipoMovimiento.INGRESO), suma(TipoMovimiento.GASTO))
            }
            .sortedByDescending { (_, t) -> t.gastos + t.ingresos }

    private companion object {
        const val MESES = 12
        const val MESES_MINIMOS = 6
        const val MESES_PROMEDIO = 3

        fun dosCifras(n: Int) = n.toString().padStart(2, '0')
    }
}
