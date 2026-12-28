package com.miguel.gastos.data

import com.miguel.gastos.config.Config
import com.miguel.gastos.db.GastosDatabase

/** Preferencias del usuario. Viven en la BD para que viajen en el respaldo. */
class ConfiguracionRepository(db: GastosDatabase) {

    private val consultas = db.configuracionQueries

    var monedaPorDefecto: String
        get() = obtener(MONEDA_POR_DEFECTO) ?: Config.MONEDA_POR_DEFECTO
        set(valor) = guardar(MONEDA_POR_DEFECTO, valor)

    fun obtener(clave: String): String? = consultas.obtener(clave).executeAsOneOrNull()

    fun guardar(clave: String, valor: String) {
        consultas.guardar(clave, valor)
    }

    fun listarTodas(): Map<String, String> = consultas.listar().executeAsList().associate { it.clave to it.valor }

    private companion object {
        const val MONEDA_POR_DEFECTO = "moneda_por_defecto"
    }
}
