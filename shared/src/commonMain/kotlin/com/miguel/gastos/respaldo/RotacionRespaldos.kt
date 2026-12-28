package com.miguel.gastos.respaldo

import com.miguel.gastos.data.aTextoCompleto
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** Nombres de los respaldos automáticos y cuáles sobran. Nunca toca archivos con otro nombre. */
object RotacionRespaldos {

    // Si el nombre ya existe, el proveedor de archivos puede añadir " (1)".
    private val PROPIO = Regex("""finanzas_auto_\d{4}-\d{2}-\d{2}_\d{6}( \(\d+\))?\.json""")

    /** El orden alfabético de los nombres coincide con el cronológico. */
    fun nombre(fecha: LocalDate, hora: LocalTime): String =
        "finanzas_auto_${fecha}_${hora.aTextoCompleto().replace(":", "")}.json"

    /** Respaldos automáticos que exceden las [copias] más recientes. */
    fun sobrantes(nombres: List<String>, copias: Int): List<String> =
        nombres.filter(PROPIO::matches).sortedDescending().drop(copias.coerceAtLeast(1))
}
