package com.miguel.gastos.importacion

import com.miguel.gastos.model.TipoMovimiento
import com.miguel.gastos.util.Dinero
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import kotlin.math.abs
import kotlin.math.roundToLong

/** Fila de una hoja de cálculo, con su [numero] tal como se ve en la hoja. */
data class FilaHoja(val numero: Int, val celdas: List<String?>)

/** El archivo no se puede importar. El mensaje indica la fila con el error. */
class ImportacionException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Nombre de categoría con su emoji separado. */
data class NombreCategoria(val nombre: String, val emoji: String?) {
    companion object {
        /** Separa el emoji inicial: `🤑 Sueldo` pasa a ser `Sueldo` con emoji `🤑`. */
        fun de(texto: String): NombreCategoria {
            val limpio = texto.trim()
            val prefijo = limpio.takeWhile { !it.isLetterOrDigit() }
            val resto = limpio.drop(prefijo.length).trim()
            // Los emojis están por encima de U+2000; así no se confunden con signos como "(" o "¿".
            val esEmoji = resto.isNotEmpty() && prefijo.any { it.code > 0x2000 }
            return if (esEmoji) NombreCategoria(resto, prefijo.trim()) else NombreCategoria(limpio, null)
        }
    }
}

/** Movimiento leído del archivo. Cuentas y categorías van por nombre. */
data class MovimientoArchivo(
    val fila: Int,
    val tipo: TipoMovimiento,
    val fecha: LocalDate,
    val hora: LocalTime,
    val montoCentavos: Long,
    val moneda: String,
    val cuenta: String,
    val cuentaDestino: String? = null,
    val categoria: NombreCategoria? = null,
    val subcategoria: NombreCategoria? = null,
    val nota: String? = null,
    val descripcion: String? = null,
    val etiqueta: String? = null,
)

/** Exportación `.xlsx` de otra app de finanzas, ya interpretada. */
class ArchivoImportado private constructor(val movimientos: List<MovimientoArchivo>) {

    /** Moneda de cada cuenta del archivo, por nombre y en orden de aparición. */
    val cuentas: Map<String, String> = buildMap {
        for (m in movimientos) {
            for (nombre in listOfNotNull(m.cuenta, m.cuentaDestino)) {
                val moneda = getOrPut(nombre) { m.moneda }
                if (moneda != m.moneda) {
                    throw ImportacionException("Fila ${m.fila}: la cuenta \"$nombre\" aparece con dos monedas ($moneda y ${m.moneda}).")
                }
            }
        }
    }

    companion object {
        private const val FECHA = 0
        private const val CUENTA = 1
        private const val CATEGORIA = 2
        private const val SUBCATEGORIA = 3
        private const val NOTA = 4
        private const val MONEDA_BASE = 5
        private const val TIPO = 6
        private const val ETIQUETA = 7
        private const val DESCRIPCION = 8
        private const val IMPORTE = 9
        private const val MONEDA = 10

        private val CABECERA = listOf(
            "Fecha", "Cuenta", "Categoría", "Subcategorías", "Nota", "USD", "Ingreso/Gasto", "Etiqueta",
            "Descripción", "Importe", "Moneda", "Cuenta",
        )

        /** Interpreta todas las filas; si una es inválida, no se importa ninguna. */
        fun leer(filas: List<FilaHoja>): ArchivoImportado {
            val conDatos = filas.filter { fila -> fila.celdas.any { !it.isNullOrBlank() } }
            val cabecera = conDatos.firstOrNull()?.celdas.orEmpty().map { it.orEmpty().trim() }
            val coincide = CABECERA.indices.all {
                // La sexta columna es el código de la moneda base, que cambia según el usuario.
                it == MONEDA_BASE || cabecera.getOrNull(it).equals(CABECERA[it], ignoreCase = true)
            }
            if (!coincide) {
                throw ImportacionException("El archivo no tiene el formato esperado. Debe incluir, en español, columnas como Fecha, Cuenta, Categoría e Importe.")
            }
            if (conDatos.size == 1) throw ImportacionException("El archivo no contiene movimientos.")
            return ArchivoImportado(conDatos.drop(1).map(::interpretar))
        }

        private fun interpretar(fila: FilaHoja): MovimientoArchivo {
            fun fallar(mensaje: String): Nothing = throw ImportacionException("Fila ${fila.numero}: $mensaje")
            fun texto(columna: Int) = fila.celdas.getOrNull(columna)?.trim()?.ifEmpty { null }

            val momento = texto(FECHA)?.let(::momentoDe) ?: fallar("la fecha \"${texto(FECHA).orEmpty()}\" no es válida.")
            val importe = texto(IMPORTE)?.let(::centavosDe) ?: fallar("el importe \"${texto(IMPORTE).orEmpty()}\" no es válido.")
            if (importe <= 0) fallar("el importe debe ser mayor que cero.")
            val categoria = texto(CATEGORIA) ?: fallar("falta la categoría.")
            val esAjuste = NombreCategoria.de(categoria).nombre.equals("Modificar saldo", ignoreCase = true)

            val base = MovimientoArchivo(
                fila = fila.numero,
                tipo = TipoMovimiento.GASTO,
                fecha = momento.date,
                hora = momento.time,
                montoCentavos = importe,
                moneda = texto(MONEDA) ?: fallar("falta la moneda."),
                cuenta = texto(CUENTA) ?: fallar("falta la cuenta."),
                nota = texto(NOTA),
                descripcion = texto(DESCRIPCION),
                etiqueta = texto(ETIQUETA),
            )
            fun conCategoria(tipo: TipoMovimiento) = base.copy(
                tipo = tipo,
                categoria = NombreCategoria.de(categoria),
                subcategoria = texto(SUBCATEGORIA)?.let(NombreCategoria::de),
            )
            return when (val tipo = texto(TIPO)?.lowercase()) {
                "gasto" ->
                    if (esAjuste) base.copy(tipo = TipoMovimiento.AJUSTE, montoCentavos = -importe)
                    else conCategoria(TipoMovimiento.GASTO)
                "ingreso" ->
                    if (esAjuste) base.copy(tipo = TipoMovimiento.AJUSTE) else conCategoria(TipoMovimiento.INGRESO)
                // En una transferencia, la columna de categoría lleva la cuenta de destino.
                "dinero gastado" -> {
                    if (categoria == base.cuenta) fallar("la transferencia tiene la misma cuenta de origen y destino.")
                    base.copy(tipo = TipoMovimiento.TRANSFERENCIA, cuentaDestino = categoria)
                }
                else -> fallar("tipo de movimiento desconocido \"${tipo.orEmpty()}\".")
            }
        }

        /** Número de serie de Excel (días desde el 30/12/1899) o texto `2026-08-31 11:19:30`. */
        private fun momentoDe(texto: String): LocalDateTime? {
            val serie = texto.toDoubleOrNull()
            if (serie == null) return runCatching { LocalDateTime.parse(texto.replace(' ', 'T')) }.getOrNull()
            if (serie < 1 || serie > 2_958_465) return null
            val segundos = (serie * 86_400).roundToLong()
            val fecha = LocalDate(1899, 12, 30).plus(segundos / 86_400, DateTimeUnit.DAY)
            return LocalDateTime(fecha, LocalTime.fromSecondOfDay((segundos % 86_400).toInt()))
        }

        /** Las celdas numéricas pueden traer ruido binario, como `25.280000000000001`. */
        private fun centavosDe(texto: String): Long? {
            Dinero.parsear(texto)?.let { return it }
            val valor = texto.toDoubleOrNull()?.takeIf { abs(it) < 1e12 } ?: return null
            val centavos = (valor * 100).roundToLong()
            return centavos.takeIf { abs(valor * 100 - it) < 1e-3 }
        }
    }
}
