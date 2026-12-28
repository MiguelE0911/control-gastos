package com.miguel.gastos.service

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Rango de fechas con ambos extremos incluidos. */
data class Periodo(val desde: LocalDate, val hasta: LocalDate) {

    /** Mes de [desde] como `yyyy-MM`. */
    val claveMes: String get() = desde.toString().take(7)

    /** Mes completo situado [meses] después (o antes, si es negativo) del mes de [desde]. */
    fun desplazarMeses(meses: Int): Periodo = mesDe(desde.plus(meses, DateTimeUnit.MONTH))

    /** Días en filas de siete, de lunes a domingo; `null` en los huecos fuera del periodo. */
    fun semanas(): List<List<LocalDate?>> {
        val huecos = List<LocalDate?>(desde.dayOfWeek.isoDayNumber - 1) { null }
        val dias = generateSequence(desde) { it.plus(1, DateTimeUnit.DAY) }.takeWhile { it <= hasta }
        return (huecos + dias).chunked(7).map { it + List(7 - it.size) { null } }
    }

    companion object {
        fun mesDe(fecha: LocalDate): Periodo {
            val inicio = LocalDate(fecha.year, fecha.month, 1)
            return Periodo(inicio, inicio.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY))
        }
    }
}
