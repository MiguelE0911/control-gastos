package com.miguel.gastos.service

import com.miguel.gastos.data.aModelo
import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.model.Movimiento
import kotlinx.datetime.LocalDate

/** Condiciones de búsqueda; las que son `null` o vacías no filtran. */
data class FiltroMovimientos(
    /** Se busca en nota, descripción, etiqueta, cuentas y categorías. */
    val texto: String = "",
    val cuentaId: Long? = null,
    /** Una categoría principal incluye sus subcategorías. */
    val categoriaId: Long? = null,
    val etiqueta: String? = null,
    val desde: LocalDate? = null,
    val hasta: LocalDate? = null,
) {
    val vacio: Boolean get() = this == FiltroMovimientos(texto = texto) && texto.isBlank()
}

/**
 * Búsqueda de movimientos, del más reciente al más antiguo. SQL acota por fechas y el resto se compara aquí, porque
 * `LIKE` de SQLite no ignora acentos ni mayúsculas acentuadas.
 */
class BuscadorMovimientos(private val db: GastosDatabase) {

    fun buscar(filtro: FiltroMovimientos): List<Movimiento> = db.transactionWithResult {
        val cuentas = db.cuentaQueries.listar().executeAsList().associate { it.id to normalizar(it.nombre) }
        val categorias = db.categoriaQueries.listar().executeAsList().associateBy { it.id }
        val nombresCategoria = categorias.mapValues { (_, c) ->
            normalizar(listOfNotNull(c.padre_id?.let(categorias::get)?.nombre, c.nombre).joinToString(" "))
        }
        val palabras = normalizar(filtro.texto).split(' ').filter { it.isNotEmpty() }

        db.movimientoQueries
            .listarEntre(filtro.desde?.toString() ?: "0000", filtro.hasta?.toString() ?: "9999-99")
            .executeAsList()
            .filter { m ->
                (filtro.cuentaId == null || m.cuenta_id == filtro.cuentaId || m.cuenta_destino_id == filtro.cuentaId) &&
                    (filtro.categoriaId == null || m.categoria_id == filtro.categoriaId ||
                        m.categoria_id?.let(categorias::get)?.padre_id == filtro.categoriaId) &&
                    (filtro.etiqueta == null || m.etiqueta == filtro.etiqueta) &&
                    (palabras.isEmpty() || listOfNotNull(
                        m.nota?.let(::normalizar), m.descripcion?.let(::normalizar), m.etiqueta?.let(::normalizar),
                        cuentas[m.cuenta_id], m.cuenta_destino_id?.let(cuentas::get),
                        m.categoria_id?.let(nombresCategoria::get),
                    ).let { campos -> palabras.all { palabra -> campos.any { palabra in it } } })
            }
            .map { it.aModelo() }
    }

    private fun normalizar(texto: String): String = buildString(texto.length) {
        for (letra in texto.lowercase()) {
            val i = CON_ACENTO.indexOf(letra)
            append(if (i >= 0) SIN_ACENTO[i] else letra)
        }
    }

    private companion object {
        const val CON_ACENTO = "áàäâéèëêíìïîóòöôúùüûñ"
        const val SIN_ACENTO = "aaaaeeeeiiiioooouuuun"
    }
}
