package com.miguel.gastos.android

import android.app.Application

class GastosApplication : Application() {
    val datos by lazy { Datos(this) }
}
