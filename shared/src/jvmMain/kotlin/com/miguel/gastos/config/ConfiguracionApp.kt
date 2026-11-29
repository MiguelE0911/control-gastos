package com.miguel.gastos.config

import java.io.File
import java.util.Properties

/**
 * Configuración centralizada del escritorio (JVM).
 *
 * La ruta de la base de datos se resuelve con esta precedencia:
 * 1. Propiedad de sistema `-Dgastos.db.ruta=...`
 * 2. Clave `db.ruta` en `~/.control-gastos/config.properties`
 * 3. Por defecto: `~/.control-gastos/control_gastos.db`
 *
 * El valor puede ser un archivo `.db` o una carpeta (en cuyo caso se usa
 * `<carpeta>/control_gastos.db`), útil para apuntar a una carpeta sincronizada
 * (Syncthing, Dropbox, etc.). Se admite `~` al inicio de la ruta.
 */
object ConfiguracionApp {

    const val PROPIEDAD_SISTEMA_DB = "gastos.db.ruta"
    const val CLAVE_DB = "db.ruta"
    const val NOMBRE_ARCHIVO_CONFIG = "config.properties"
    private const val CARPETA_APP = ".control-gastos"

    private val home: File get() = File(System.getProperty("user.home"))

    /** Carpeta de la aplicación: `~/.control-gastos`. */
    @JvmStatic
    fun carpetaApp(): File = File(home, CARPETA_APP)

    /** Archivo de configuración opcional: `~/.control-gastos/config.properties`. */
    @JvmStatic
    fun archivoConfig(): File = File(carpetaApp(), NOMBRE_ARCHIVO_CONFIG)

    /** Ruta efectiva de la base de datos según la configuración actual. */
    @JvmStatic
    fun rutaBaseDatos(): File =
        resolverRutaDb(System.getProperty(PROPIEDAD_SISTEMA_DB), leerPropiedades(archivoConfig()), home)

    /** Lógica pura de resolución (testeable). */
    fun resolverRutaDb(propiedadSistema: String?, propiedades: Properties, home: File): File {
        val configurada = propiedadSistema?.takeIf { it.isNotBlank() }
            ?: propiedades.getProperty(CLAVE_DB)?.takeIf { it.isNotBlank() }
            ?: return File(File(home, CARPETA_APP), Config.DB_NAME)

        val ruta = expandirHome(configurada.trim(), home)
        val esCarpeta = ruta.isDirectory || !ruta.name.contains('.')
        return if (esCarpeta) File(ruta, Config.DB_NAME) else ruta
    }

    private fun expandirHome(ruta: String, home: File): File = when {
        ruta == "~" -> home
        ruta.startsWith("~/") || ruta.startsWith("~\\") -> File(home, ruta.substring(2))
        else -> File(ruta)
    }

    private fun leerPropiedades(archivo: File): Properties = Properties().apply {
        if (archivo.isFile) {
            archivo.reader(Charsets.UTF_8).use { load(it) }
        }
    }
}
