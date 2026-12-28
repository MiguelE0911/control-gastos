package com.miguel.gastos.service

import com.miguel.gastos.model.Frecuencia
import com.miguel.gastos.model.Recurrente
import com.miguel.gastos.model.TipoMovimiento
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** Fechas y validación de las reglas recurrentes. */
object ReglasRecurrente {

    /** Devuelve el primer error de la repetición, o `null`. El movimiento se valida aparte. */
    fun validar(r: Recurrente): String? = when {
        r.movimiento.tipo == TipoMovimiento.AJUSTE -> "Un ajuste no se puede repetir."
        r.intervalo !in 1..99 -> "El intervalo va de 1 a 99."
        r.cuotasTotal != null && r.cuotasTotal !in 1..999 -> "El número de cuotas va de 1 a 999."
        r.cuotasTotal != null && r.cuotasGeneradas > r.cuotasTotal -> "Ya se registraron ${r.cuotasGeneradas} cuotas."
        r.cuotasTotal != null && r.fechaFin != null -> "Elige una fecha final o un número de cuotas, no ambos."
        r.fechaFin != null && r.fechaFin < r.movimiento.fecha -> "La fecha final es anterior a la de inicio."
        else -> null
    }

    /**
     * Primera fecha de la regla posterior a [actual]. Se cuenta desde el inicio y no desde la anterior: así una regla del
     * día 31 pasa por el 28 de febrero y vuelve al 31 de marzo.
     */
    fun siguiente(r: Recurrente, actual: LocalDate): LocalDate {
        val unidad = when (r.frecuencia) {
            Frecuencia.SEMANAL -> DateTimeUnit.WEEK
            Frecuencia.MENSUAL -> DateTimeUnit.MONTH
            Frecuencia.ANUAL -> DateTimeUnit.YEAR
        }
        return generateSequence(0) { it + r.intervalo }.map { r.movimiento.fecha.plus(it, unidad) }.first { it > actual }
    }
}
