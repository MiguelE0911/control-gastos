package com.miguel.gastos.data

import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.ReglaException
import com.miguel.gastos.model.TipoMovimiento
import com.miguel.gastos.service.Periodo
import com.miguel.gastos.service.ValidadorMovimiento
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

class MovimientoRepository(private val db: GastosDatabase) {

    private val consultas = db.movimientoQueries

    /** Todos, del más reciente al más antiguo. */
    fun listarTodos(): List<Movimiento> = consultas.listar().executeAsList().map { it.aModelo() }

    fun listarEntre(periodo: Periodo): List<Movimiento> =
        consultas.listarEntre(periodo.desde.toString(), periodo.hasta.toString()).executeAsList().map { it.aModelo() }

    /** Movimientos en los que [cuentaId] es origen o destino. */
    fun listarPorCuenta(cuentaId: Long, periodo: Periodo): List<Movimiento> =
        consultas.listarPorCuenta(cuentaId, periodo.desde.toString(), periodo.hasta.toString())
            .executeAsList().map { it.aModelo() }

    fun buscarPorId(id: Long): Movimiento? = consultas.buscarPorId(id).executeAsOneOrNull()?.aModelo()

    fun etiquetas(): List<String> = consultas.etiquetas().executeAsList()

    fun insertar(movimiento: Movimiento): Long = db.transactionWithResult {
        val nuevo = normalizar(movimiento)
        validar(nuevo, anterior = null)
        val id = consultas.siguienteId().executeAsOne()
        db.insertarFila(nuevo, id)
        id
    }

    fun actualizar(movimiento: Movimiento) = db.transaction {
        val anterior = buscarPorId(movimiento.id) ?: throw ReglaException("El movimiento no existe.")
        val m = normalizar(movimiento)
        validar(m, anterior)
        consultas.actualizar(
            m.tipo.name, m.fecha.toString(), m.hora?.aTextoCompleto(), m.montoCentavos, m.cuentaId,
            m.cuentaDestinoId, m.categoriaId, m.nota, m.descripcion, m.etiqueta, m.id,
        )
    }

    /**
     * Crea el `AJUSTE` que deja la cuenta con [saldoReal] en [fecha]. Devuelve `false`, sin crear nada, si el
     * saldo ya coincide.
     */
    fun ajustarSaldo(cuentaId: Long, saldoReal: Long, fecha: LocalDate, hora: LocalTime): Boolean =
        db.transactionWithResult {
            val actual = db.cuentaQueries.saldos(fecha.toString()).executeAsList().find { it.id == cuentaId }?.saldo
                ?: throw ReglaException("La cuenta no existe.")
            if (actual == saldoReal) return@transactionWithResult false
            insertar(Movimiento(TipoMovimiento.AJUSTE, fecha, saldoReal - actual, cuentaId, hora))
            true
        }

    fun eliminar(id: Long) {
        consultas.eliminar(id)
    }

    private fun normalizar(m: Movimiento) =
        m.copy(nota = m.nota.limpio(), descripcion = m.descripcion.limpio(), etiqueta = m.etiqueta.limpio())

    private fun validar(m: Movimiento, anterior: Movimiento?) {
        fun cuenta(id: Long) = db.cuentaQueries.buscarPorId(id).executeAsOneOrNull()?.aModelo()
        val error = ValidadorMovimiento.validar(
            movimiento = m,
            cuenta = cuenta(m.cuentaId),
            destino = m.cuentaDestinoId?.let(::cuenta),
            categoria = m.categoriaId?.let { db.categoriaQueries.buscarPorId(it).executeAsOneOrNull()?.aModelo() },
            anterior = anterior,
        )
        if (error != null) throw ReglaException(error)
    }
}
