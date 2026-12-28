package com.miguel.gastos.android

import android.app.Application
import android.content.Context
import android.net.Uri
import com.miguel.gastos.android.respaldo.CarpetaRespaldo
import com.miguel.gastos.android.respaldo.RespaldoAutomatico
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.GrupoCuenta
import com.miguel.gastos.respaldo.RotacionRespaldos
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class RespaldoAutomaticoTest {

    private class CarpetaFalsa : CarpetaRespaldo {
        val archivos = mutableMapOf<String, String>()
        var falla: Exception? = null
        override fun nombres() = archivos.keys.toList()
        override fun guardar(nombre: String, texto: String) {
            falla?.let { throw it }
            archivos[nombre] = texto
        }
        override fun borrar(nombre: String) { archivos.remove(nombre) }
    }

    private val app: Application = RuntimeEnvironment.getApplication()
    private val datos = Datos(app)
    private val carpeta = CarpetaFalsa()

    private fun automatico(conCarpeta: Boolean = true): RespaldoAutomatico {
        if (conCarpeta) {
            val uri = Uri.parse("content://prueba/tree/primary%3ARespaldos")
            app.getSharedPreferences("respaldo", Context.MODE_PRIVATE).edit().putString("carpeta", uri.toString()).commit()
        }
        return RespaldoAutomatico(app, datos) { carpeta }
    }

    private fun crearCuenta() = runBlocking {
        datos.escribir { cuentas.insertar(Cuenta(grupos.insertar(GrupoCuenta("Bancos")), "Banco", "USD")) }
    }

    @Test
    fun guardaUnRespaldoValidoYBorraLosViejos() = runBlocking {
        crearCuenta()
        val viejos = (1..4).map { RotacionRespaldos.nombre(LocalDate(2020, 1, it), LocalTime(8, 0)) }
        viejos.forEach { carpeta.archivos[it] = "" }
        carpeta.archivos["importante.json"] = "no tocar"
        val automatico = automatico().apply { elegirCopias(2) }

        assertTrue(automatico.respaldar())
        assertEquals(3, carpeta.archivos.size)
        assertEquals("no tocar", carpeta.archivos["importante.json"])
        assertTrue(viejos.last() in carpeta.archivos)
        val nuevo = carpeta.archivos.entries.single { it.key !in viejos && it.key != "importante.json" }.value
        assertEquals(1, datos.leer { respaldo.leer(nuevo) }.numeroCuentas)
        assertEquals("Respaldos", automatico.estado.value.carpeta)
        assertFalse(automatico.estado.value.antiguo(System.currentTimeMillis()))
    }

    @Test
    fun siFallaConservaLosAnterioresYExplicaElMotivo() = runBlocking {
        crearCuenta()
        val viejo = RotacionRespaldos.nombre(LocalDate(2020, 1, 1), LocalTime(8, 0))
        carpeta.archivos[viejo] = ""
        carpeta.falla = SecurityException()
        val automatico = automatico().apply { elegirCopias(1) }
        assertFalse(automatico.respaldar())
        assertEquals(setOf(viejo), carpeta.archivos.keys)
        assertTrue("permiso" in automatico.estado.value.error!!)
        assertNull(automatico.estado.value.ultimo)

        carpeta.falla = null
        assertTrue(automatico.respaldar())
        assertNull(automatico.estado.value.error)
        assertNotNull(automatico.estado.value.ultimo)
    }

    @Test
    fun sinDatosNoReemplazaNadaYSinCarpetaAvisa() = runBlocking {
        assertTrue(automatico().respaldar())
        assertTrue(carpeta.archivos.isEmpty())
        app.getSharedPreferences("respaldo", Context.MODE_PRIVATE).edit().clear().commit()
        val sinCarpeta = automatico(conCarpeta = false)
        assertFalse(sinCarpeta.respaldar())
        assertTrue("carpeta" in sinCarpeta.estado.value.error!!)
    }
}
