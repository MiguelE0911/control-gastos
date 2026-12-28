package com.miguel.gastos.android

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/** Registra cada día los movimientos recurrentes, aunque no se abra la app. */
class TareaRecurrentes(context: Context, parametros: WorkerParameters) : CoroutineWorker(context, parametros) {

    override suspend fun doWork(): Result = try {
        (applicationContext as GastosApplication).datos.registrarRecurrentes()
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Al abrir la app se vuelve a intentar, y nada se pierde: se registra todo lo pendiente.
        Log.e("Finanzas", "No se registraron los recurrentes", e)
        Result.failure()
    }

    companion object {
        fun programar(context: Context) {
            val tarea = PeriodicWorkRequestBuilder<TareaRecurrentes>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("recurrentes", ExistingPeriodicWorkPolicy.KEEP, tarea)
        }
    }
}
