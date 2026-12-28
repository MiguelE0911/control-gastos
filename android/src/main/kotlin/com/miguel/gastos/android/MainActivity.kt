package com.miguel.gastos.android

import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.miguel.gastos.android.ui.AppFinanzas
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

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
        // También al volver, por si cambió el día. Si la BD no se puede abrir, la pantalla inicial muestra el motivo.
        lifecycleScope.launch {
            try {
                app.datos.registrarRecurrentes()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Finanzas", "No se registraron los recurrentes", e)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Girar la pantalla no es salir de la app.
        if (!isChangingConfigurations) app.bloqueo.alSalir()
    }
}
