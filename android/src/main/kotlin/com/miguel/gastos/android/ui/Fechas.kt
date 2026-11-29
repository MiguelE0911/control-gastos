package com.miguel.gastos.android.ui

import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import java.util.Calendar

/**
 * Utilidades de fecha para Android.
 *
 * "Hoy" se obtiene con la API de plataforma (`java.util.Calendar`), evitando depender
 * de `Clock`/`TimeZone` de kotlinx-datetime (que en 0.8.0 vive en `kotlin.time`).
 * Los rangos de período se calculan en `:shared` (`FiltroGastos`).
 */
object Fechas {

    fun hoy(): LocalDate {
        val c = Calendar.getInstance()
        return LocalDate(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    fun formatear(fecha: LocalDate): String =
        "%02d/%02d/%04d".format(fecha.day, fecha.month.number, fecha.year)
}
