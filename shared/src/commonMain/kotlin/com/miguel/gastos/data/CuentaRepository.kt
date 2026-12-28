package com.miguel.gastos.data

import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.model.Comportamiento
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.ReglaException
import com.miguel.gastos.model.exigir

class CuentaRepository(private val db: GastosDatabase) {

    private val consultas = db.cuentaQueries

    fun listarTodas(): List<Cuenta> = consultas.listar().executeAsList().map { it.aModelo() }

    fun buscarPorId(id: Long): Cuenta? = consultas.buscarPorId(id).executeAsOneOrNull()?.aModelo()

    /** La añade al final de su grupo y devuelve su id. */
    fun insertar(cuenta: Cuenta): Long = db.transactionWithResult {
        val id = consultas.siguienteId().executeAsOne()
        val nueva = normalizar(cuenta).copy(orden = consultas.siguienteOrden(cuenta.grupoId).executeAsOne())
        validar(nueva)
        db.insertarFila(nueva, id)
        id
    }

    /** Actualiza los datos editables; el archivado se cambia con [archivar] y [desarchivar]. */
    fun actualizar(cuenta: Cuenta) = db.transaction {
        val anterior = existente(cuenta.id)
        exigir(cuenta.moneda == anterior.moneda || !tieneMovimientos(cuenta.id)) {
            "No se puede cambiar la moneda de una cuenta con movimientos."
        }
        val orden = if (cuenta.grupoId == anterior.grupoId) anterior.orden
        else consultas.siguienteOrden(cuenta.grupoId).executeAsOne()
        guardar(normalizar(cuenta).copy(orden = orden, archivada = anterior.archivada))
    }

    fun archivar(id: Long) = db.transaction { guardar(existente(id).copy(archivada = true)) }

    fun desarchivar(id: Long) = db.transaction { guardar(existente(id).copy(archivada = false)) }

    fun tieneMovimientos(id: Long): Boolean = db.movimientoQueries.contarPorCuenta(id).executeAsOne() > 0

    fun eliminar(id: Long) = db.transaction {
        exigir(!tieneMovimientos(id)) { "La cuenta tiene movimientos; solo se puede archivar." }
        exigir(db.recurrenteQueries.listar().executeAsList().none { it.cuenta_id == id || it.cuenta_destino_id == id }) {
            "La cuenta tiene movimientos recurrentes; elimínalos antes."
        }
        db.plantillaQueries.quitarCuenta(id)
        consultas.eliminar(id)
    }

    fun reordenar(ids: List<Long>) = db.transaction {
        ids.forEachIndexed { orden, id -> consultas.actualizarOrden(orden.toLong(), id) }
    }

    private fun existente(id: Long) = buscarPorId(id) ?: throw ReglaException("La cuenta no existe.")

    /** Los días de corte y pago solo tienen sentido en tarjetas de crédito. */
    private fun normalizar(c: Cuenta): Cuenta {
        val esTarjeta = c.comportamiento == Comportamiento.TARJETA_CREDITO
        return c.copy(
            nombre = c.nombre.trim(),
            nota = c.nota.limpio(),
            diaCorte = c.diaCorte.takeIf { esTarjeta },
            diaPago = c.diaPago.takeIf { esTarjeta },
        )
    }

    private fun guardar(c: Cuenta) {
        validar(c)
        consultas.actualizar(
            c.grupoId, c.nombre, c.comportamiento.name, c.saldoInicialCentavos, c.moneda, c.incluirEnTotal.aLong(),
            c.diaCorte?.toLong(), c.diaPago?.toLong(), c.nota, c.orden, c.archivada.aLong(), c.id,
        )
    }

    private fun validar(c: Cuenta) {
        exigir(c.nombre.isNotBlank()) { "Escribe un nombre para la cuenta." }
        exigir(c.moneda.isNotBlank()) { "Indica la moneda de la cuenta." }
        exigir(listOfNotNull(c.diaCorte, c.diaPago).all { it in 1..31 }) { "Los días de corte y pago van de 1 a 31." }
        val grupo = db.grupoCuentaQueries.buscarPorId(c.grupoId).executeAsOneOrNull()
        exigir(grupo != null) { "Elige un grupo para la cuenta." }
        if (c.archivada) return
        exigir(grupo?.archivado == 0L) { "El grupo de la cuenta está archivado." }
        exigir(listarTodas().none { it.id != c.id && !it.archivada && it.nombre.equals(c.nombre, ignoreCase = true) }) {
            "Ya existe una cuenta llamada \"${c.nombre}\"."
        }
    }
}
