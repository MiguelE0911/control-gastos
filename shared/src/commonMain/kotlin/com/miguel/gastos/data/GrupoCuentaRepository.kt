package com.miguel.gastos.data

import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.model.GrupoCuenta
import com.miguel.gastos.model.ReglaException
import com.miguel.gastos.model.exigir

class GrupoCuentaRepository(private val db: GastosDatabase) {

    private val consultas = db.grupoCuentaQueries

    fun listarTodos(): List<GrupoCuenta> = consultas.listar().executeAsList().map { it.aModelo() }

    fun buscarPorId(id: Long): GrupoCuenta? = consultas.buscarPorId(id).executeAsOneOrNull()?.aModelo()

    /** Lo añade al final de la lista y devuelve su id. */
    fun insertar(grupo: GrupoCuenta): Long = db.transactionWithResult {
        val id = consultas.siguienteId().executeAsOne()
        val nuevo = grupo.copy(nombre = grupo.nombre.trim(), orden = consultas.siguienteOrden().executeAsOne())
        validar(nuevo)
        db.insertarFila(nuevo, id)
        id
    }

    fun renombrar(id: Long, nombre: String) = db.transaction {
        guardar(existente(id).copy(nombre = nombre.trim()))
    }

    fun archivar(id: Long) = db.transaction {
        exigir(cuentasDe(id).none { it.archivada == 0L }) { "Archiva o mueve antes las cuentas del grupo." }
        guardar(existente(id).copy(archivado = true))
    }

    fun desarchivar(id: Long) = db.transaction { guardar(existente(id).copy(archivado = false)) }

    fun eliminar(id: Long) = db.transaction {
        exigir(cuentasDe(id).isEmpty()) { "El grupo tiene cuentas; solo se puede archivar." }
        consultas.eliminar(id)
    }

    fun reordenar(ids: List<Long>) = db.transaction {
        ids.forEachIndexed { orden, id -> consultas.actualizarOrden(orden.toLong(), id) }
    }

    private fun cuentasDe(id: Long) = db.cuentaQueries.listar().executeAsList().filter { it.grupo_id == id }

    private fun existente(id: Long) = buscarPorId(id) ?: throw ReglaException("El grupo no existe.")

    private fun guardar(grupo: GrupoCuenta) {
        validar(grupo)
        consultas.actualizar(grupo.nombre, grupo.orden, grupo.archivado.aLong(), grupo.id)
    }

    private fun validar(grupo: GrupoCuenta) {
        exigir(grupo.nombre.isNotBlank()) { "Escribe un nombre para el grupo." }
        exigir(
            grupo.archivado || listarTodos().none {
                it.id != grupo.id && !it.archivado && it.nombre.equals(grupo.nombre, ignoreCase = true)
            }
        ) { "Ya existe un grupo llamado \"${grupo.nombre}\"." }
    }
}
