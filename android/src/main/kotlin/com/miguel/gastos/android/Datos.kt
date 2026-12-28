package com.miguel.gastos.android

import android.content.Context
import android.util.Log
import com.miguel.gastos.android.ui.Fechas
import com.miguel.gastos.config.Config
import com.miguel.gastos.data.AndroidDriverFactory
import com.miguel.gastos.data.BaseDatos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream

/** Acceso a la BD desde los ViewModels, siempre en `Dispatchers.IO`. */
class Datos(private val context: Context) {

    private val base by lazy { BaseDatos(AndroidDriverFactory.createDriver(context)) }

    private val _cambios = MutableStateFlow(0)

    /** Cambia después de cada escritura, para que las pantallas vuelvan a leer. */
    val cambios: StateFlow<Int> = _cambios.asStateFlow()

    private val carpetaRespaldos get() = File(context.filesDir, "respaldos")

    suspend fun <T> leer(bloque: BaseDatos.() -> T): T = withContext(Dispatchers.IO) { base.bloque() }

    suspend fun <T> escribir(bloque: BaseDatos.() -> T): T {
        val resultado = leer(bloque)
        _cambios.update { it + 1 }
        return resultado
    }

    /** Registra los movimientos recurrentes pendientes hasta hoy y deja programada la tarea diaria si hace falta. */
    suspend fun registrarRecurrentes() {
        val resultado = leer { recurrentes.generarPendientes(Fechas.hoy()) }
        resultado.pausados.forEach { Log.w("Finanzas", "Repetición pausada: $it") }
        if (resultado.generados > 0 || resultado.pausados.isNotEmpty()) _cambios.update { it + 1 }
        // Los datos ya están guardados; sin la tarea diaria, lo pendiente se registra al abrir la app.
        if (resultado.quedanActivos) runCatching { TareaRecurrentes.programar(context) }
            .onFailure { Log.w("Finanzas", "No se programó la tarea diaria", it) }
    }

    suspend fun copiarBaseDatos(salida: OutputStream) = leer {
        copiarArchivo { context.getDatabasePath(Config.DB_NAME).inputStream().use { it.copyTo(salida) } }
    }

    /** Guarda los datos actuales en la app antes de reemplazarlos. Conserva las últimas copias. */
    suspend fun guardarCopiaPrevia() = leer {
        carpetaRespaldos.mkdirs()
        // Se escribe con otro nombre para no dejar como válida una copia a medias.
        val temporal = File(carpetaRespaldos, "copia.tmp")
        temporal.writeText(respaldo.exportarJson())
        check(temporal.renameTo(File(carpetaRespaldos, "${System.currentTimeMillis()}.json"))) {
            "No se pudo guardar la copia previa."
        }
        copiasPrevias().drop(MAXIMO_COPIAS).forEach { it.delete() }
    }

    suspend fun ultimaCopiaPrevia(): File? = withContext(Dispatchers.IO) { copiasPrevias().firstOrNull() }

    private fun copiasPrevias(): List<File> =
        carpetaRespaldos.listFiles { archivo -> archivo.extension == "json" }.orEmpty().sortedByDescending { it.name }

    private companion object {
        const val MAXIMO_COPIAS = 5
    }
}
