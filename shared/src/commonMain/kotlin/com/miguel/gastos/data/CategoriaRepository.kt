package com.miguel.gastos.data

import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.ReglaException
import com.miguel.gastos.model.exigir

class CategoriaRepository(private val db: GastosDatabase) {

    private val consultas = db.categoriaQueries

    fun listarTodas(): List<Categoria> = consultas.listar().executeAsList().map { it.aModelo() }

    fun buscarPorId(id: Long): Categoria? = consultas.buscarPorId(id).executeAsOneOrNull()?.aModelo()

    /** La añade al final de las de su tipo y devuelve su id. */
    fun insertar(categoria: Categoria): Long = db.transactionWithResult {
        val id = consultas.siguienteId().executeAsOne()
        val nueva = normalizar(categoria).copy(orden = consultas.siguienteOrden(categoria.tipo.name).executeAsOne())
        validar(nueva)
        db.insertarFila(nueva, id)
        id
    }

    /** Cambia nombre, emoji o padre. El tipo no se puede cambiar. */
    fun actualizar(categoria: Categoria) = db.transaction {
        val anterior = existente(categoria.id)
        exigir(categoria.tipo == anterior.tipo) { "No se puede cambiar el tipo de una categoría." }
        exigir(categoria.padreId == null || subcategoriasDe(categoria.id).isEmpty()) {
            "Una categoría con subcategorías no puede ser subcategoría de otra."
        }
        // Una subcategoría no tiene presupuesto propio.
        if (categoria.padreId != null) db.presupuestoQueries.eliminarDeCategoria(categoria.id)
        guardar(normalizar(categoria).copy(orden = anterior.orden, archivada = anterior.archivada))
    }

    /** Archiva también sus subcategorías. */
    fun archivar(id: Long) = db.transaction { consultas.archivarConSubcategorias(id) }

    fun desarchivar(id: Long) = db.transaction { guardar(existente(id).copy(archivada = false)) }

    fun tieneMovimientos(id: Long): Boolean = db.movimientoQueries.contarPorCategoria(id).executeAsOne() > 0

    fun eliminar(id: Long) = db.transaction {
        exigir(!tieneMovimientos(id)) { "La categoría tiene movimientos; solo se puede archivar." }
        exigir(subcategoriasDe(id).isEmpty()) { "La categoría tiene subcategorías; elimínalas antes o archívala." }
        exigir(db.recurrenteQueries.listar().executeAsList().none { it.categoria_id == id }) {
            "La categoría tiene movimientos recurrentes; elimínalos antes."
        }
        db.plantillaQueries.quitarCategoria(id)
        db.presupuestoQueries.eliminarDeCategoria(id)
        consultas.eliminar(id)
    }

    /**
     * Pasa los movimientos de [origenId] a [destinoId] y archiva la de origen. Su presupuesto también pasa, salvo que
     * la de destino ya tenga uno o sea una subcategoría.
     */
    fun fusionar(origenId: Long, destinoId: Long) = db.transaction {
        val origen = existente(origenId)
        val destino = existente(destinoId)
        exigir(origenId != destinoId) { "Elige dos categorías distintas." }
        exigir(origen.tipo == destino.tipo) { "Solo se pueden fusionar categorías del mismo tipo." }
        exigir(!destino.archivada) { "La categoría de destino está archivada." }
        exigir(subcategoriasDe(origenId).none { !it.archivada || tieneMovimientos(it.id) }) {
            "Fusiona antes las subcategorías de \"${origen.nombre}\"."
        }
        db.movimientoQueries.cambiarCategoria(destinoId, origenId)
        db.recurrenteQueries.cambiarCategoria(destinoId, origenId)
        db.plantillaQueries.cambiarCategoria(destinoId, origenId)
        val destinoConPresupuesto = db.presupuestoQueries.listar().executeAsList().any { it.categoria_id == destinoId }
        if (destino.padreId == null && !destinoConPresupuesto) db.presupuestoQueries.cambiarCategoria(destinoId, origenId)
        else db.presupuestoQueries.eliminarDeCategoria(origenId)
        consultas.archivarConSubcategorias(origenId)
    }

    fun reordenar(ids: List<Long>) = db.transaction {
        ids.forEachIndexed { orden, id -> consultas.actualizarOrden(orden.toLong(), id) }
    }

    private fun subcategoriasDe(id: Long) = listarTodas().filter { it.padreId == id }

    private fun existente(id: Long) = buscarPorId(id) ?: throw ReglaException("La categoría no existe.")

    private fun normalizar(c: Categoria) = c.copy(nombre = c.nombre.trim(), emoji = c.emoji.limpio())

    private fun guardar(c: Categoria) {
        validar(c)
        consultas.actualizar(c.nombre, c.emoji, c.padreId, c.orden, c.archivada.aLong(), c.id)
    }

    private fun validar(c: Categoria) {
        exigir(c.nombre.isNotBlank()) { "Escribe un nombre para la categoría." }
        if (c.padreId != null) {
            val padre = buscarPorId(c.padreId)
            exigir(padre != null && padre.id != c.id) { "La categoría principal no es válida." }
            exigir(padre?.padreId == null) { "Solo se admiten dos niveles de categorías." }
            exigir(padre?.tipo == c.tipo) { "La subcategoría debe ser del mismo tipo que su categoría." }
            exigir(c.archivada || padre?.archivada == false) { "La categoría principal está archivada." }
        }
        exigir(
            c.archivada || listarTodas().none {
                it.id != c.id && !it.archivada && it.tipo == c.tipo && it.padreId == c.padreId &&
                    it.nombre.equals(c.nombre, ignoreCase = true)
            }
        ) { "Ya existe una categoría llamada \"${c.nombre}\"." }
    }
}
