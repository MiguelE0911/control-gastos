package com.miguel.gastos.data

import app.cash.sqldelight.db.SqlDriver
import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.model.Gasto
import com.miguel.gastos.model.GastoFijo
import com.miguel.gastos.model.GastoOcio
import com.miguel.gastos.model.GastoVariable
import com.miguel.gastos.db.Gastos
import kotlinx.datetime.LocalDate

/** Resultado de [GastoRepository.importar]. */
data class ResultadoImportacion(val importados: Int, val omitidos: Int)

/**
 * Repositorio multiplataforma de gastos.
 * API síncrona (JVM-first): en Android se invoca desde `Dispatchers.IO`.
 */
class GastoRepository(driver: SqlDriver) {

    private val database = GastosDatabase(driver)
    private val queries = database.gastoQueries

    fun insertar(gasto: Gasto) {
        queries.insertar(
            tipo = gasto.tipoGasto,
            descripcion = gasto.descripcion,
            monto = gasto.monto,
            fecha = gasto.fecha.toString(),
            dia_pago = when (gasto) {
                is GastoFijo -> gasto.diaPago.toLong()
                else -> null
            },
            subcategoria = when (gasto) {
                is GastoVariable -> gasto.subcategoria
                else -> null
            },
            es_recurrente = when (gasto) {
                is GastoOcio -> if (gasto.esRecurrente) 1L else 0L
                else -> null
            },
        )
        // Actualizar el ID generado por AUTOINCREMENT
        gasto.id = queries.ultimoId().executeAsOne().toInt()
    }

    fun buscarPorId(id: Int): Gasto? =
        queries.buscarPorId(id.toLong()).executeAsOneOrNull()?.toDomain()

    fun listarTodos(): List<Gasto> =
        queries.listarTodos().executeAsList().map { it.toDomain() }

    fun actualizar(gasto: Gasto) {
        queries.actualizar(
            descripcion = gasto.descripcion,
            monto = gasto.monto,
            fecha = gasto.fecha.toString(),
            dia_pago = when (gasto) {
                is GastoFijo -> gasto.diaPago.toLong()
                else -> null
            },
            subcategoria = when (gasto) {
                is GastoVariable -> gasto.subcategoria
                else -> null
            },
            es_recurrente = when (gasto) {
                is GastoOcio -> if (gasto.esRecurrente) 1L else 0L
                else -> null
            },
            id = gasto.id.toLong(),
        )
    }

    fun eliminar(id: Int) {
        queries.eliminar(id.toLong())
    }

    /**
     * Inserta en una sola transacción los gastos de un respaldo, omitiendo los que ya existen.
     *
     * Dos gastos se consideran iguales si coinciden tipo, descripción, monto, fecha y detalle.
     * La comparación cuenta repeticiones: si el archivo trae 2 gastos idénticos y la BD ya
     * tiene 1, se inserta solo 1. Así reimportar el mismo archivo es idempotente sin perder
     * gastos legítimamente repetidos (p. ej. dos cafés iguales el mismo día).
     */
    fun importar(gastos: List<Gasto>): ResultadoImportacion {
        var importados = 0
        database.transaction {
            val existentes = mutableMapOf<List<Any>, Int>()
            for (g in listarTodos()) {
                val clave = g.claveContenido()
                existentes[clave] = (existentes[clave] ?: 0) + 1
            }
            for (g in gastos) {
                val clave = g.claveContenido()
                val pendientes = existentes[clave] ?: 0
                if (pendientes > 0) {
                    existentes[clave] = pendientes - 1
                } else {
                    insertar(g)
                    importados++
                }
            }
        }
        return ResultadoImportacion(importados = importados, omitidos = gastos.size - importados)
    }

    /**
     * No-op: el ciclo de vida del `SqlDriver` lo gestiona quien lo crea
     * (`DriverFactory` en escritorio, la `Application` en Android).
     */
    fun cerrar() = Unit
}

/** Clave de contenido (sin `id`) usada para detectar duplicados al importar. */
private fun Gasto.claveContenido(): List<Any> = listOf(tipoGasto, descripcion, monto, fecha, detalle)

private fun Gastos.toDomain(): Gasto {
    val fechaLocal = LocalDate.parse(fecha)
    return when (tipo) {
        "FIJO" -> GastoFijo(
            descripcion = descripcion,
            monto = monto,
            fecha = fechaLocal,
            diaPago = (dia_pago ?: 0L).toInt(),
            id = id.toInt(),
        )
        "VARIABLE" -> GastoVariable(
            descripcion = descripcion,
            monto = monto,
            fecha = fechaLocal,
            subcategoria = subcategoria ?: "",
            id = id.toInt(),
        )
        "OCIO" -> GastoOcio(
            descripcion = descripcion,
            monto = monto,
            fecha = fechaLocal,
            esRecurrente = (es_recurrente ?: 0L) != 0L,
            id = id.toInt(),
        )
        else -> error("Tipo de gasto desconocido: $tipo")
    }
}
