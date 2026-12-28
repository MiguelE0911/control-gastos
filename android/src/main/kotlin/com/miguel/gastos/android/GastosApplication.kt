package com.miguel.gastos.android

import android.app.Application
import com.miguel.gastos.android.respaldo.RespaldoAutomatico
import com.miguel.gastos.android.seguridad.Bloqueo

class GastosApplication : Application() {
    val datos by lazy { Datos(this) }
    val respaldoAutomatico by lazy { RespaldoAutomatico(this, datos) }

    val bloqueo by lazy { Bloqueo(this) }

    override fun onCreate() {
        super.onCreate()
        respaldoAutomatico.asegurarProgramado()
    }
}
