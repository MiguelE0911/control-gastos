package com.miguel.gastos.data

import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.db.Presupuestos
import com.miguel.gastos.model.Presupuesto
import com.miguel.gastos.model.TipoCategoria
import com.miguel.gastos.model.exigir

class PresupuestoRepository(private val db: GastosDatabase) {

    private val consultas = db.presupuestoQueries

    /** Presupuestos que rigen en [mes] (`yyyy-MM`); el total, sin categoría, va primero. */
    fun vigentes(mes: String): List<Presupuesto> {
        val archivadas = db.categoriaQueries.listar().executeAsList().filter { it.archivada == 1L }.map { it.id }.toSet()
        return listarTodos()
            .filter { it.desdeMes <= mes && it.categoriaId !in archivadas }
            .groupBy { it.categoriaId }
            .mapNotNull { (_, registros) -> registros.maxBy { it.desdeMes }.takeIf { it.montoCentavos > 0 } }
            .sortedBy { it.categoriaId ?: 0 }
    }

    /** Fija el monto desde [mes] en adelante; los meses anteriores conservan el suyo. */
    fun definir(categoriaId: Long?, montoCentavos: Long, mes: String) = db.transaction {
        exigir(montoCentavos > 0) { "El presupuesto debe ser mayor que cero." }
        if (categoriaId != null) {
            val categoria = db.categoriaQueries.buscarPorId(categoriaId).executeAsOneOrNull()
            exigir(categoria != null && categoria.tipo == TipoCategoria.GASTO.name && categoria.padre_id == null) {
                "El presupuesto necesita una categoría principal de gastos."
            }
        }
        guardar(categoriaId, montoCentavos, mes)
    }

    /** Deja de aplicarlo desde [mes]; los meses anteriores lo conservan. */
    fun quitar(categoriaId: Long?, mes: String) = db.transaction {
        val registros = listarTodos().filter { it.categoriaId == categoriaId }
        registros.filter { it.desdeMes >= mes }.forEach { consultas.eliminar(it.id) }
        if (registros.any { it.desdeMes < mes }) guardar(categoriaId, 0, mes)
    }

    private fun guardar(categoriaId: Long?, monto: Long, mes: String) {
        val existente = listarTodos().find { it.categoriaId == categoriaId && it.desdeMes == mes }
        if (existente != null) consultas.actualizarMonto(monto, existente.id)
        else consultas.insertar(consultas.siguienteId().executeAsOne(), categoriaId, monto, mes)
    }

    private fun listarTodos() = consultas.listar().executeAsList().map { it.aModelo() }
}

internal fun Presupuestos.aModelo() = Presupuesto(categoria_id, monto_centavos, desde_mes, id)
