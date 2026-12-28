package com.miguel.gastos.android.seguridad

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Huella, rostro o bloqueo del teléfono, con el diálogo del sistema. */
object Biometria {

    /** `BIOMETRIC_WEAK` incluye la huella y también el reconocimiento facial de la mayoría de teléfonos. */
    fun disponible(actividad: FragmentActivity?): Boolean = puede(actividad, BIOMETRIC_WEAK)

    /** El teléfono tiene PIN, patrón o biometría para recuperar el acceso. */
    fun hayBloqueoDelTelefono(actividad: FragmentActivity?): Boolean =
        puede(actividad, BIOMETRIC_WEAK or DEVICE_CREDENTIAL)

    fun pedir(actividad: FragmentActivity, titulo: String, conBloqueoDelTelefono: Boolean = false, onCorrecto: () -> Unit) {
        val respuesta = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onCorrecto()
        }
        val opciones = BiometricPrompt.PromptInfo.Builder().setTitle(titulo).apply {
            if (conBloqueoDelTelefono) {
                setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            } else {
                setAllowedAuthenticators(BIOMETRIC_WEAK)
                setNegativeButtonText("Usar contraseña")
            }
        }.build()
        BiometricPrompt(actividad, ContextCompat.getMainExecutor(actividad), respuesta).authenticate(opciones)
    }

    // Antes de Android 9 el diálogo no es del sistema y exige un tema AppCompat, que la app no usa.
    private fun puede(actividad: FragmentActivity?, tipos: Int): Boolean =
        actividad != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            BiometricManager.from(actividad).canAuthenticate(tipos) == BiometricManager.BIOMETRIC_SUCCESS
}
