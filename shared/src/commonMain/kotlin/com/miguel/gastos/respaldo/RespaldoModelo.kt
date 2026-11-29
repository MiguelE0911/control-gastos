package com.miguel.gastos.respaldo

import com.miguel.gastos.model.Gasto
import com.miguel.gastos.model.GastoFijo
import com.miguel.gastos.model.GastoOcio
import com.miguel.gastos.model.GastoVariable
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/** Formatos de respaldo soportados. */
enum class FormatoRespaldo(val extension: String, val mimeType: String) {
    JSON("json", "application/json"),
    CSV("csv", "text/csv"),
}

/** Error de formato o contenido al leer un respaldo. El mensaje indica la línea/registro. */
class FormatoRespaldoException(mensaje: String, causa: Throwable? = null) : Exception(mensaje, causa)

/** Documento raíz del respaldo JSON. */
@Serializable
data class Respaldo(
    val version: Int = VERSION_ACTUAL,
    val gastos: List<GastoRespaldo>,
) {
    companion object {
        const val VERSION_ACTUAL = 1
    }
}

/**
 * Representación plana y estable de un gasto para respaldo.
 *
 * No incluye `id`: al importar siempre se crean registros nuevos, así un respaldo
 * puede llevarse a otra base de datos (p. ej. de escritorio a Android) sin conflictos.
 */
@Serializable
data class GastoRespaldo(
    val tipo: String,
    val descripcion: String,
    val monto: Double,
    val fecha: String,
    val diaPago: Int? = null,
    val subcategoria: String? = null,
    val esRecurrente: Boolean? = null,
)

internal fun Gasto.aRespaldo(): GastoRespaldo = GastoRespaldo(
    tipo = tipoGasto,
    descripcion = descripcion,
    monto = monto,
    fecha = fecha.toString(),
    diaPago = (this as? GastoFijo)?.diaPago,
    subcategoria = (this as? GastoVariable)?.subcategoria,
    esRecurrente = (this as? GastoOcio)?.esRecurrente,
)

/**
 * Convierte a dominio validando solo lo estructural (tipo, fecha, monto, día de pago),
 * de forma que cualquier dato que la BD pueda contener sea re-importable.
 *
 * @param ubicacion texto para los mensajes de error (p. ej. "línea 3" o "registro 2").
 */
internal fun GastoRespaldo.aDominio(ubicacion: String): Gasto {
    fun error(msg: String): Nothing = throw FormatoRespaldoException("$ubicacion: $msg")

    if (!monto.isFinite()) error("monto inválido ($monto)")
    val fechaLocal = try {
        LocalDate.parse(fecha.trim())
    } catch (e: IllegalArgumentException) {
        error("fecha inválida '$fecha' (se espera AAAA-MM-DD)")
    }
    return when (tipo.trim().uppercase()) {
        "FIJO" -> GastoFijo(
            descripcion = descripcion,
            monto = monto,
            fecha = fechaLocal,
            diaPago = diaPago ?: error("falta el día de pago para un gasto FIJO"),
        )
        "VARIABLE" -> GastoVariable(
            descripcion = descripcion,
            monto = monto,
            fecha = fechaLocal,
            subcategoria = subcategoria.orEmpty(),
        )
        "OCIO" -> GastoOcio(
            descripcion = descripcion,
            monto = monto,
            fecha = fechaLocal,
            esRecurrente = esRecurrente ?: false,
        )
        else -> error("tipo de gasto desconocido '$tipo' (FIJO, VARIABLE u OCIO)")
    }
}
