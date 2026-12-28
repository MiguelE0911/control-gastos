package com.miguel.gastos.respaldo

import kotlinx.serialization.Serializable

/** Contenido del respaldo JSON. Montos en centavos, fechas ISO-8601 y horas `HH:mm:ss`. */
@Serializable
internal data class Respaldo(
    val version: Int,
    val grupos: List<GrupoRespaldo>,
    val cuentas: List<CuentaRespaldo>,
    val categorias: List<CategoriaRespaldo>,
    val movimientos: List<MovimientoRespaldo>,
    val configuracion: Map<String, String>,
    /** Los respaldos anteriores a la Fase 3 no lo traen. */
    val presupuestos: List<PresupuestoRespaldo> = emptyList(),
    /** Los respaldos anteriores a la Fase 4 no traen recurrentes ni plantillas. */
    val recurrentes: List<RecurrenteRespaldo> = emptyList(),
    val plantillas: List<PlantillaRespaldo> = emptyList(),
) {
    companion object {
        const val VERSION_ACTUAL = 2
    }
}

/** Se lee antes que el resto para dar un error claro con versiones no admitidas. */
@Serializable
internal data class CabeceraRespaldo(val version: Int? = null)

@Serializable
internal data class GrupoRespaldo(val id: Long, val nombre: String, val orden: Long, val archivado: Boolean)

@Serializable
internal data class CuentaRespaldo(
    val id: Long,
    val grupoId: Long,
    val nombre: String,
    val comportamiento: String,
    val saldoInicialCentavos: Long,
    val moneda: String,
    val incluirEnTotal: Boolean,
    val diaCorte: Int? = null,
    val diaPago: Int? = null,
    val nota: String? = null,
    val orden: Long,
    val archivada: Boolean,
)

@Serializable
internal data class CategoriaRespaldo(
    val id: Long,
    val tipo: String,
    val nombre: String,
    val emoji: String? = null,
    val padreId: Long? = null,
    val orden: Long,
    val archivada: Boolean,
)

@Serializable
internal data class MovimientoRespaldo(
    val id: Long,
    val tipo: String,
    val fecha: String,
    val hora: String? = null,
    val montoCentavos: Long,
    val cuentaId: Long,
    val cuentaDestinoId: Long? = null,
    val categoriaId: Long? = null,
    val nota: String? = null,
    val descripcion: String? = null,
    val etiqueta: String? = null,
    val recurrenteId: Long? = null,
)

@Serializable
internal data class PresupuestoRespaldo(
    val id: Long,
    val categoriaId: Long? = null,
    val montoCentavos: Long,
    val desdeMes: String,
)

@Serializable
internal data class RecurrenteRespaldo(
    val id: Long,
    val tipo: String,
    val montoCentavos: Long,
    val cuentaId: Long,
    val cuentaDestinoId: Long? = null,
    val categoriaId: Long? = null,
    val nota: String? = null,
    val descripcion: String? = null,
    val etiqueta: String? = null,
    val frecuencia: String,
    val intervalo: Int,
    val fechaInicio: String,
    val proximaFecha: String,
    val fechaFin: String? = null,
    val cuotasTotal: Int? = null,
    val cuotasGeneradas: Int,
    val activo: Boolean,
)

@Serializable
internal data class PlantillaRespaldo(
    val id: Long,
    val nombre: String,
    val tipo: String,
    val montoCentavos: Long? = null,
    val cuentaId: Long? = null,
    val cuentaDestinoId: Long? = null,
    val categoriaId: Long? = null,
    val nota: String? = null,
    val descripcion: String? = null,
    val etiqueta: String? = null,
    val orden: Long,
)

/** El archivo no es un respaldo válido. El mensaje indica el registro con el error. */
class FormatoRespaldoException(message: String, cause: Throwable? = null) : Exception(message, cause)
