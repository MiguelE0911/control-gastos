package com.miguel.gastos.data

import com.miguel.gastos.config.Config
import com.miguel.gastos.db.GastosDatabase
import com.miguel.gastos.model.Tema

/** Preferencias del usuario. Viven en la BD para que viajen en el respaldo. */
class ConfiguracionRepository(db: GastosDatabase) {

    private val consultas = db.configuracionQueries

    var monedaPorDefecto: String
        get() = obtener(MONEDA_POR_DEFECTO) ?: Config.MONEDA_POR_DEFECTO
        set(valor) = guardar(MONEDA_POR_DEFECTO, valor)

    var tema: Tema
        get() = Tema.entries.find { it.name == obtener(TEMA) } ?: Tema.SISTEMA
        set(valor) = guardar(TEMA, valor.name)

    /** Tono del color de acento (0 a 359), o `null` para usar los colores del sistema. Sin elegir, el de la marca. */
    var acento: Int?
        get() = when (val valor = obtener(COLOR_ACENTO)) {
            ACENTO_DINAMICO -> null
            else -> valor?.toIntOrNull()?.takeIf { it in 0..359 } ?: ACENTO_POR_DEFECTO
        }
        set(valor) = guardar(COLOR_ACENTO, valor?.toString() ?: ACENTO_DINAMICO)

    fun obtener(clave: String): String? = consultas.obtener(clave).executeAsOneOrNull()

    fun guardar(clave: String, valor: String) {
        consultas.guardar(clave, valor)
    }

    fun listarTodas(): Map<String, String> = consultas.listar().executeAsList().associate { it.clave to it.valor }

    companion object {
        /** Verde azulado del logo. */
        const val ACENTO_POR_DEFECTO = 175

        private const val TEMA = "tema"
        private const val COLOR_ACENTO = "color_acento"
        private const val ACENTO_DINAMICO = "dinamico"
        private const val MONEDA_POR_DEFECTO = "moneda_por_defecto"
    }
}
