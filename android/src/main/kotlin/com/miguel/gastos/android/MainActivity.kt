package com.miguel.gastos.android

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.miguel.gastos.android.ui.AppFinanzas

/** `FragmentActivity` porque lo exige el diálogo de huella y rostro. */
class MainActivity : FragmentActivity() {

    private val app get() = application as GastosApplication

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppFinanzas(app.datos, app.respaldoAutomatico, app.bloqueo) }
    }

    override fun onStart() {
        super.onStart()
        app.bloqueo.alVolver()
    }

    override fun onStop() {
        super.onStop()
        // Girar la pantalla no es salir de la app.
        if (!isChangingConfigurations) app.bloqueo.alSalir()
    }
}
