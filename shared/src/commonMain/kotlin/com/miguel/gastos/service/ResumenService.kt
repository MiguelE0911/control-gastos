package com.miguel.gastos.service

import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.model.TipoCategoria
import kotlinx.datetime.LocalDate

data class Totales(val ingresos: Long = 0, val gastos: Long = 0) {
    val balance: Long get() = ingresos - gastos
}

/** Totales de ingresos y gastos en centavos. Excluyen transferencias y ajustes. */
class ResumenService(private val db: GastosDatabase) {

    fun totales(periodo: Periodo, moneda: String): Totales =
        db.movimientoQueries.totales(periodo.desde.toString(), periodo.hasta.toString(), moneda)
            .executeAsList()
            .map { it.tipo to it.total }
            .aTotales()

    /** Solo incluye los días con ingresos o gastos. */
    fun porDia(periodo: Periodo, moneda: String): Map<LocalDate, Totales> =
        db.movimientoQueries.totalesPorDia(periodo.desde.toString(), periodo.hasta.toString(), moneda)
            .executeAsList()
            .groupBy({ LocalDate.parse(it.fecha) }, { it.tipo to it.total })
            .mapValues { it.value.aTotales() }

    /** Total por id de categoría raíz, de mayor a menor. */
    fun porCategoria(periodo: Periodo, tipo: TipoCategoria, moneda: String): Map<Long, Long> =
        db.movimientoQueries
            .totalesPorCategoria(periodo.desde.toString(), periodo.hasta.toString(), moneda, tipo.name)
            .executeAsList()
            .associate { it.raiz_id to it.total }

    private fun List<Pair<String, Long>>.aTotales(): Totales {
        val porTipo = toMap()
        return Totales(ingresos = porTipo["INGRESO"] ?: 0, gastos = porTipo["GASTO"] ?: 0)
    }
}
