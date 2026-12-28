package com.miguel.gastos.android

import android.app.Application
import com.miguel.gastos.android.seguridad.Bloqueo
import com.miguel.gastos.android.seguridad.Intento
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class BloqueoTest {

    private val app: Application = RuntimeEnvironment.getApplication()
    private var ahora = 1_000_000L
    private fun abrir() = Bloqueo(app, { ahora }, { ahora })

    @Test
    fun laContrasenaSobreviveAlReinicioYNoSeGuardaEnClaro() = runBlocking {
        assertFalse(abrir().estado.value.bloqueada)
        abrir().definir("clave ñ1")
        val otra = abrir()
        assertTrue(otra.estado.value.bloqueada)
        assertEquals(Intento.Incorrecto, otra.comprobar("clave"))
        assertEquals(Intento.Correcto, otra.comprobar("clave ñ1"))
        assertTrue(app.getSharedPreferences("bloqueo", 0).all.values.none { "clave" in it.toString() })
        assertThrows(IllegalArgumentException::class.java) { runBlocking { otra.definir("123") } }

        otra.quitar()
        assertFalse(abrir().estado.value.bloqueada)
    }

    @Test
    fun variosFallosObliganAEsperar() = runBlocking {
        abrir().definir("1234")
        val bloqueo = abrir()
        repeat(4) { assertEquals(Intento.Incorrecto, bloqueo.comprobar("0000")) }
        assertEquals(Intento.Esperar(30), bloqueo.comprobar("0000"))
        // Ni la correcta ni reiniciar la app evitan la espera.
        assertEquals(Intento.Esperar(30), abrir().comprobar("1234"))
        ahora += 30_000
        assertEquals(Intento.Esperar(60), bloqueo.comprobar("0000"))
        ahora += 60_000
        assertEquals(Intento.Correcto, bloqueo.comprobar("1234"))
        assertEquals(Intento.Incorrecto, bloqueo.comprobar("0000"))
    }

    @Test
    fun seBloqueaAlVolverSegunLaEspera() = runBlocking {
        val bloqueo = abrir()
        bloqueo.alSalir(); ahora += 999_000; bloqueo.alVolver()
        assertFalse(bloqueo.estado.value.bloqueada)

        bloqueo.definir("1234")
        bloqueo.alSalir(); ahora += 59_000; bloqueo.alVolver()
        assertFalse(bloqueo.estado.value.bloqueada)
        bloqueo.alSalir(); ahora += 60_000; bloqueo.alVolver()
        assertTrue(bloqueo.estado.value.bloqueada)
        bloqueo.desbloquear()
        bloqueo.elegirEspera(0)
        bloqueo.alSalir(); bloqueo.alVolver()
        assertTrue(bloqueo.estado.value.bloqueada)
    }
}
