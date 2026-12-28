package com.miguel.gastos.android.ui

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Fecha y hora del dispositivo. La lógica compartida las recibe como parámetro. */
object Fechas {

    private val MESES = listOf(
        "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre",
        "Noviembre", "Diciembre",
    )

    private val DIAS = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")

    fun hoy(): LocalDate {
        val c = Calendar.getInstance()
        return LocalDate(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    fun ahora(): LocalTime {
        val c = Calendar.getInstance()
        return LocalTime(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), c.get(Calendar.SECOND))
    }

    fun formatear(fecha: LocalDate): String =
        "%02d/%02d/%04d".format(fecha.day, fecha.month.number, fecha.year)

    /** Fecha y hora a partir de milisegundos, por ejemplo `28/12/2026 16:05`. */
    fun momento(milisegundos: Long): String =
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ROOT).format(Date(milisegundos))

    /** Por ejemplo, `Lunes 28`. */
    fun dia(fecha: LocalDate): String = "${DIAS[fecha.dayOfWeek.isoDayNumber - 1]} ${fecha.day}"

    fun mes(fecha: LocalDate): String = "${MESES[fecha.month.number - 1]} ${fecha.year}"
}
