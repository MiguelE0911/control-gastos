package com.miguel.gastos.data

import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.model.Plantilla
import com.miguel.gastos.model.TipoMovimiento
import com.miguel.gastos.model.exigir

class PlantillaRepository(private val db: GastosDatabase) {

    private val consultas = db.plantillaQueries

    fun listarTodas(): List<Plantilla> = consultas.listar().executeAsList().map { it.aModelo() }

    fun insertar(plantilla: Plantilla): Long = db.transactionWithResult {
        exigir(plantilla.tipo != TipoMovimiento.AJUSTE) { "Un ajuste no puede ser una plantilla." }
        val id = consultas.siguienteId().executeAsOne()
        db.insertarFila(
            plantilla.copy(
                nombre = nombreValido(plantilla.nombre),
                nota = plantilla.nota.limpio(),
                descripcion = plantilla.descripcion.limpio(),
                etiqueta = plantilla.etiqueta.limpio(),
                orden = consultas.siguienteOrden().executeAsOne(),
            ),
            id,
        )
        id
    }

    fun renombrar(id: Long, nombre: String) {
        consultas.renombrar(nombreValido(nombre), id)
    }

    fun eliminar(id: Long) {
        consultas.eliminar(id)
    }

    fun reordenar(ids: List<Long>) = db.transaction {
        ids.forEachIndexed { orden, id -> consultas.actualizarOrden(orden.toLong(), id) }
    }

    private fun nombreValido(nombre: String): String {
        exigir(nombre.isNotBlank()) { "Escribe un nombre para la plantilla." }
        return nombre.trim()
    }
}
