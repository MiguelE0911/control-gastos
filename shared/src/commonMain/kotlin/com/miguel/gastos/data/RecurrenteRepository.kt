package com.miguel.gastos.data

import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.Recurrente
import com.miguel.gastos.model.ReglaException
import com.miguel.gastos.model.exigir
import com.miguel.gastos.service.ReglasRecurrente
import com.miguel.gastos.service.ValidadorMovimiento
import kotlinx.datetime.LocalDate

/** Resultado de registrar lo pendiente. [pausados] son las reglas que ya no se pueden aplicar, con el motivo. */
data class ResultadoRecurrentes(val generados: Int, val pausados: List<String>, val quedanActivos: Boolean)

class RecurrenteRepository(private val db: GastosDatabase) {

    private val consultas = db.recurrenteQueries

    /** Primero los activos, por próxima fecha. */
    fun listarTodos(): List<Recurrente> = consultas.listar().executeAsList().map { it.aModelo() }

    fun buscarPorId(id: Long): Recurrente? = listarTodos().find { it.id == id }

    fun insertar(recurrente: Recurrente): Long = db.transactionWithResult {
        val nuevo = normalizar(recurrente).copy(proximaFecha = recurrente.movimiento.fecha, cuotasGeneradas = 0, activo = true)
        validar(nuevo)
        val id = consultas.siguienteId().executeAsOne()
        db.insertarFila(nuevo, id)
        id
    }

    /**
     * Cambia la regla para los próximos movimientos; los ya registrados no se tocan. La fecha del movimiento es la próxima:
     * si cambia, o cambia la frecuencia, pasa a ser la nueva referencia.
     */
    fun actualizar(recurrente: Recurrente) = db.transaction {
        val anterior = existente(recurrente.id)
        val nuevo = normalizar(recurrente)
        val mismaSerie = nuevo.movimiento.fecha == anterior.proximaFecha &&
            nuevo.frecuencia == anterior.frecuencia && nuevo.intervalo == anterior.intervalo
        val conFechas = nuevo.copy(
            movimiento = if (mismaSerie) nuevo.movimiento.copy(fecha = anterior.movimiento.fecha) else nuevo.movimiento,
            proximaFecha = nuevo.movimiento.fecha,
            cuotasGeneradas = anterior.cuotasGeneradas,
        )
        validar(conFechas)
        guardar(conFechas.copy(activo = !conFechas.terminado))
    }

    fun pausar(id: Long) = db.transaction { guardar(existente(id).copy(activo = false)) }

    /** Continúa desde [hoy]: lo que correspondía a la pausa no se registra. */
    fun reanudar(id: Long, hoy: LocalDate) = db.transaction {
        var regla = existente(id)
        while (regla.proximaFecha < hoy) regla = regla.copy(proximaFecha = ReglasRecurrente.siguiente(regla, regla.proximaFecha))
        exigir(!regla.terminado) { "Esta repetición ya terminó." }
        validar(regla)
        guardar(regla.copy(activo = true))
    }

    /** Los movimientos ya registrados se conservan. */
    fun eliminar(id: Long) = db.transaction {
        consultas.desvincularMovimientos(id)
        consultas.eliminar(id)
    }

    /**
     * Registra todos los movimientos con fecha hasta [hoy] y avanza cada regla en la misma transacción, así que repetir la
     * llamada no duplica nada.
     */
    fun generarPendientes(hoy: LocalDate): ResultadoRecurrentes = db.transactionWithResult {
        var generados = 0
        val pausados = mutableListOf<String>()
        for (inicial in listarTodos().filter { it.activo }) {
            var regla = inicial
            while (!regla.terminado && regla.proximaFecha <= hoy) {
                val movimiento = movimientoDe(regla)
                val error = errorDe(movimiento)
                if (error != null) {
                    pausados += "${movimiento.nota ?: "Movimiento recurrente"}: $error"
                    regla = regla.copy(activo = false)
                    break
                }
                db.insertarFila(movimiento, db.movimientoQueries.siguienteId().executeAsOne())
                generados++
                regla = regla.copy(
                    proximaFecha = ReglasRecurrente.siguiente(regla, regla.proximaFecha),
                    cuotasGeneradas = regla.cuotasGeneradas + 1,
                )
            }
            if (regla.terminado) regla = regla.copy(activo = false)
            if (regla != inicial) guardar(regla)
        }
        ResultadoRecurrentes(generados, pausados, listarTodos().any { it.activo })
    }

    private fun movimientoDe(r: Recurrente): Movimiento {
        val cuota = r.cuotasTotal?.let { "(${r.cuotasGeneradas + 1}/$it)" }
        return r.movimiento.copy(
            fecha = r.proximaFecha,
            nota = listOfNotNull(r.movimiento.nota, cuota).joinToString(" ").ifEmpty { null },
            recurrenteId = r.id,
        )
    }

    private fun normalizar(r: Recurrente) = r.copy(
        movimiento = with(r.movimiento) {
            copy(nota = nota.limpio(), descripcion = descripcion.limpio(), etiqueta = etiqueta.limpio(), hora = null, id = 0)
        },
    )

    private fun validar(r: Recurrente) {
        val error = ReglasRecurrente.validar(r) ?: errorDe(r.movimiento)
        if (error != null) throw ReglaException(error)
    }

    private fun errorDe(m: Movimiento): String? {
        fun cuenta(id: Long) = db.cuentaQueries.buscarPorId(id).executeAsOneOrNull()?.aModelo()
        return ValidadorMovimiento.validar(
            m, cuenta(m.cuentaId), m.cuentaDestinoId?.let(::cuenta),
            m.categoriaId?.let { db.categoriaQueries.buscarPorId(it).executeAsOneOrNull()?.aModelo() },
        )
    }

    private fun existente(id: Long) = buscarPorId(id) ?: throw ReglaException("El movimiento recurrente no existe.")

    private fun guardar(r: Recurrente) = with(r.movimiento) {
        consultas.actualizar(
            tipo.name, montoCentavos, cuentaId, cuentaDestinoId, categoriaId, nota, descripcion, etiqueta,
            r.frecuencia.name, r.intervalo.toLong(), fecha.toString(), r.proximaFecha.toString(), r.fechaFin?.toString(),
            r.cuotasTotal?.toLong(), r.cuotasGeneradas.toLong(), r.activo.aLong(), r.id,
        )
    }
}
