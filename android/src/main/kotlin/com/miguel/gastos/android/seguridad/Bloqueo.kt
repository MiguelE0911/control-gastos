package com.miguel.gastos.android.seguridad

import android.content.Context
import android.os.SystemClock
import android.util.Base64
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class EstadoBloqueo(
    val conContrasena: Boolean = false,
    val biometria: Boolean = false,
    /** Segundos fuera de la app antes de volver a pedir la contraseña. */
    val espera: Int = 60,
    val bloqueada: Boolean = false,
)

sealed interface Intento {
    data object Correcto : Intento
    data object Incorrecto : Intento
    data class Esperar(val segundos: Long) : Intento
}

/**
 * Acceso a la app con contraseña. Se guarda en las preferencias del teléfono, no en la BD, para que restaurar un
 * respaldo no cambie la contraseña. Protege la entrada a la app; no cifra los datos.
 */
class Bloqueo(
    context: Context,
    private val reloj: () -> Long = SystemClock::elapsedRealtime,
    private val hora: () -> Long = System::currentTimeMillis,
) {
    private val preferencias = context.getSharedPreferences("bloqueo", Context.MODE_PRIVATE)
    private val _estado = MutableStateFlow(
        EstadoBloqueo(
            conContrasena = preferencias.contains(HUELLA),
            biometria = preferencias.getBoolean(BIOMETRIA, false),
            espera = preferencias.getInt(ESPERA, 60),
            bloqueada = preferencias.contains(HUELLA),
        )
    )
    val estado = _estado.asStateFlow()
    private var salida: Long? = null

    /** Crea o reemplaza la contraseña. */
    suspend fun definir(contrasena: String) = withContext(Dispatchers.Default) {
        require(contrasena.length >= MINIMO) { "Usa al menos $MINIMO caracteres." }
        val sal = ByteArray(16).also(SecureRandom()::nextBytes)
        val huella = derivar(contrasena, sal)
        preferencias.edit {
            putString(SAL, codificar(sal))
            putString(HUELLA, codificar(huella))
            remove(FALLOS)
            remove(HASTA)
        }
        _estado.update { it.copy(conContrasena = true) }
    }

    /** Quita la contraseña y todos los ajustes de bloqueo. */
    fun quitar() {
        preferencias.edit { clear() }
        _estado.value = EstadoBloqueo()
    }

    /** Comprueba la contraseña. Tras varios fallos seguidos hay que esperar, cada vez más. */
    suspend fun comprobar(contrasena: String): Intento = withContext(Dispatchers.Default) {
        val falta = preferencias.getLong(HASTA, 0) - hora()
        if (falta > 0) return@withContext Intento.Esperar((falta + 999) / 1_000)

        val sal = decodificar(preferencias.getString(SAL, "").orEmpty())
        val guardada = decodificar(preferencias.getString(HUELLA, "").orEmpty())
        if (sal.isNotEmpty() && MessageDigest.isEqual(derivar(contrasena, sal), guardada)) {
            preferencias.edit { remove(FALLOS).remove(HASTA) }
            return@withContext Intento.Correcto
        }
        val fallos = preferencias.getInt(FALLOS, 0) + 1
        val castigo = if (fallos < FALLOS_LIBRES) 0L else minOf(30L shl minOf(fallos - FALLOS_LIBRES, 5), 900L)
        preferencias.edit {
            putInt(FALLOS, fallos)
            if (castigo > 0) putLong(HASTA, hora() + castigo * 1_000)
        }
        if (castigo > 0) Intento.Esperar(castigo) else Intento.Incorrecto
    }

    fun desbloquear() {
        salida = null
        _estado.update { it.copy(bloqueada = false) }
    }

    fun usarBiometria(activa: Boolean) {
        preferencias.edit { putBoolean(BIOMETRIA, activa) }
        _estado.update { it.copy(biometria = activa) }
    }

    fun elegirEspera(segundos: Int) {
        preferencias.edit { putInt(ESPERA, segundos) }
        _estado.update { it.copy(espera = segundos) }
    }

    fun alSalir() {
        salida = reloj()
    }

    fun alVolver() {
        val desde = salida ?: return
        salida = null
        _estado.update { if (it.conContrasena && reloj() - desde >= it.espera * 1_000L) it.copy(bloqueada = true) else it }
    }

    private fun derivar(contrasena: String, sal: ByteArray): ByteArray {
        // SHA1 porque la variante SHA256 no existe antes de Android 8; se compensa con las iteraciones.
        val clave = PBEKeySpec(contrasena.toCharArray(), sal, ITERACIONES, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(clave).encoded
    }

    private fun codificar(datos: ByteArray) = Base64.encodeToString(datos, Base64.NO_WRAP)
    private fun decodificar(texto: String) = Base64.decode(texto, Base64.NO_WRAP)

    companion object {
        const val MINIMO = 4
        private const val ITERACIONES = 150_000
        private const val FALLOS_LIBRES = 5
        private const val SAL = "sal"
        private const val HUELLA = "huella"
        private const val BIOMETRIA = "biometria"
        private const val ESPERA = "espera"
        private const val FALLOS = "fallos"
        private const val HASTA = "hasta"
    }
}
