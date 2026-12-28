package com.miguel.gastos.service

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Rango de fechas con ambos extremos incluidos. */
data class Periodo(val desde: LocalDate, val hasta: LocalDate) {

    /** Mes completo situado [meses] después (o antes, si es negativo) del mes de [desde]. */
    fun desplazarMeses(meses: Int): Periodo = mesDe(desde.plus(meses, DateTimeUnit.MONTH))

    companion object {
        fun mesDe(fecha: LocalDate): Periodo {
            val inicio = LocalDate(fecha.year, fecha.month, 1)
            return Periodo(inicio, inicio.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY))
        }
    }
}
