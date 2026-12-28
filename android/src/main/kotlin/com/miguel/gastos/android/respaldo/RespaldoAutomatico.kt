package com.miguel.gastos.android.respaldo

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.miguel.gastos.android.Datos
import com.miguel.gastos.android.GastosApplication
import com.miguel.gastos.android.ui.Fechas
import com.miguel.gastos.respaldo.RotacionRespaldos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

enum class Frecuencia(val dias: Long) { NUNCA(0), DIARIA(1), SEMANAL(7) }

data class EstadoRespaldo(
    val frecuencia: Frecuencia = Frecuencia.NUNCA,
    /** Nombre de la carpeta elegida, para mostrar. */
    val carpeta: String? = null,
    val copias: Int = 10,
    /** Momento del último respaldo, manual o automático, en milisegundos. */
    val ultimo: Long? = null,
    /** Motivo por el que falló el último intento automático. */
    val error: String? = null,
) {
    fun antiguo(ahora: Long): Boolean = ultimo == null || ahora - ultimo > TimeUnit.DAYS.toMillis(7)
}

/**
 * Respaldo periódico a una carpeta del usuario. Sus ajustes van en las preferencias del teléfono y no en la BD, porque
 * el permiso sobre la carpeta solo vale en este dispositivo.
 */
class RespaldoAutomatico(
    private val context: Context,
    private val datos: Datos,
    private val abrirCarpeta: (Uri) -> CarpetaRespaldo = { CarpetaSaf(context, it) },
) {
    private val preferencias = context.getSharedPreferences("respaldo", Context.MODE_PRIVATE)
    private val turno = Mutex()
    private val _estado = MutableStateFlow(leerEstado())
    val estado = _estado.asStateFlow()

    private val carpeta: Uri? get() = preferencias.getString(CARPETA, null)?.let(Uri::parse)

    /** Vuelve a programar la tarea si hace falta, por ejemplo tras restaurar la app en otro teléfono. */
    fun asegurarProgramado() {
        if (_estado.value.frecuencia != Frecuencia.NUNCA) programar(ExistingPeriodicWorkPolicy.KEEP)
    }

    fun elegirFrecuencia(frecuencia: Frecuencia) {
        preferencias.edit { putString(FRECUENCIA, frecuencia.name) }
        actualizar()
        if (frecuencia == Frecuencia.NUNCA) WorkManager.getInstance(context).cancelUniqueWork(TAREA)
        else programar(ExistingPeriodicWorkPolicy.UPDATE)
    }

    fun elegirCarpeta(nueva: Uri) {
        val permisos = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(nueva, permisos)
        val anterior = carpeta
        preferencias.edit { putString(CARPETA, nueva.toString()).remove(ERROR) }
        if (anterior != null && anterior != nueva) {
            runCatching { context.contentResolver.releasePersistableUriPermission(anterior, permisos) }
        }
        actualizar()
    }

    fun elegirCopias(copias: Int) {
        preferencias.edit { putInt(COPIAS, copias) }
        actualizar()
    }

    fun registrarManual() {
        preferencias.edit { putLong(ULTIMO, System.currentTimeMillis()) }
        actualizar()
    }

    /** Guarda un respaldo y borra los que sobran. Devuelve `false` si falla, con el motivo en [estado]. */
    suspend fun respaldar(): Boolean = turno.withLock {
        try {
            val destino = abrirCarpeta(checkNotNull(carpeta) { "elige una carpeta." })
            val texto = datos.leer {
                // Sin datos no se guarda nada, para no ir reemplazando los respaldos buenos por vacíos.
                if (cuentas.listarTodas().isEmpty()) return@leer null
                respaldo.exportarJson().also {
                    destino.guardar(RotacionRespaldos.nombre(Fechas.hoy(), Fechas.ahora()), it)
                }
            }
            if (texto != null) {
                preferencias.edit { putLong(ULTIMO, System.currentTimeMillis()).remove(ERROR) }
                // El respaldo ya está a salvo: no poder borrar uno viejo no lo convierte en fallido.
                runCatching {
                    datos.leer { RotacionRespaldos.sobrantes(destino.nombres(), _estado.value.copias).forEach(destino::borrar) }
                }.onFailure { if (it is CancellationException) throw it else Log.w("Finanzas", "No se borraron respaldos antiguos", it) }
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Finanzas", "Respaldo automático fallido", e)
            val motivo = if (e is SecurityException) "ya no hay permiso sobre la carpeta; elígela de nuevo." else e.message
            preferencias.edit { putString(ERROR, motivo ?: "error desconocido.") }
            false
        } finally {
            actualizar()
        }
    }

    private fun programar(siExiste: ExistingPeriodicWorkPolicy) {
        val tarea = PeriodicWorkRequestBuilder<TareaRespaldo>(_estado.value.frecuencia.dias, TimeUnit.DAYS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(TAREA, siExiste, tarea)
    }

    private fun actualizar() {
        _estado.value = leerEstado()
    }

    private fun leerEstado() = EstadoRespaldo(
        frecuencia = Frecuencia.entries.find { it.name == preferencias.getString(FRECUENCIA, null) } ?: Frecuencia.NUNCA,
        // El id suele ser "primary:Documentos/Finanzas"; basta con la parte legible.
        carpeta = carpeta?.let { DocumentsContract.getTreeDocumentId(it).substringAfter(':').ifEmpty { "Carpeta principal" } },
        copias = preferencias.getInt(COPIAS, 10),
        ultimo = preferencias.getLong(ULTIMO, 0).takeIf { it > 0 },
        error = preferencias.getString(ERROR, null),
    )

    private companion object {
        const val TAREA = "respaldo-automatico"
        const val FRECUENCIA = "frecuencia"
        const val CARPETA = "carpeta"
        const val COPIAS = "copias"
        const val ULTIMO = "ultimo"
        const val ERROR = "error"
    }
}

/** Tarea que Android ejecuta en segundo plano, aunque la app esté cerrada. */
class TareaRespaldo(context: Context, parametros: WorkerParameters) : CoroutineWorker(context, parametros) {
    override suspend fun doWork(): Result {
        val respaldo = (applicationContext as GastosApplication).respaldoAutomatico
        return when {
            respaldo.respaldar() -> Result.success()
            // Reintenta por fallos pasajeros; después espera al siguiente periodo, con el error a la vista en la app.
            runAttemptCount < 3 -> Result.retry()
            else -> Result.failure()
        }
    }
}
