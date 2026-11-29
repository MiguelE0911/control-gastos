package com.miguel.gastos.config

/**
 * Constantes de configuración comunes a todas las plataformas.
 *
 * La configuración específica de escritorio (ruta de la BD, archivo `config.properties`)
 * vive en `jvmMain` (`ConfiguracionApp`); Android no necesita configuración externa.
 */
object Config {
    /** Nombre del archivo SQLite (igual en escritorio y Android). */
    const val DB_NAME = "control_gastos.db"
}
