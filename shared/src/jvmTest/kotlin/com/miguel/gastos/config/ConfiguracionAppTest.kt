package com.miguel.gastos.config

import java.io.File
import java.nio.file.Files
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals

class ConfiguracionAppTest {

    private val home = File("home-prueba")

    private fun props(vararg pares: Pair<String, String>) = Properties().apply {
        pares.forEach { (k, v) -> setProperty(k, v) }
    }

    @Test
    fun sinConfiguracionUsaRutaPorDefecto() {
        val ruta = ConfiguracionApp.resolverRutaDb(null, props(), home)
        assertEquals(File(File(home, ".control-gastos"), "control_gastos.db"), ruta)
    }

    @Test
    fun archivoDeConfiguracionDefineLaRuta() {
        val ruta = ConfiguracionApp.resolverRutaDb(null, props("db.ruta" to "/datos/mis_gastos.db"), home)
        assertEquals(File("/datos/mis_gastos.db"), ruta)
    }

    @Test
    fun propiedadDeSistemaTienePrioridad() {
        val ruta = ConfiguracionApp.resolverRutaDb("/sistema/g.db", props("db.ruta" to "/datos/g.db"), home)
        assertEquals(File("/sistema/g.db"), ruta)
    }

    @Test
    fun valoresEnBlancoSeIgnoran() {
        val ruta = ConfiguracionApp.resolverRutaDb("  ", props("db.ruta" to ""), home)
        assertEquals(File(File(home, ".control-gastos"), "control_gastos.db"), ruta)
    }

    @Test
    fun carpetaSinExtensionAgregaNombreDeArchivo() {
        val ruta = ConfiguracionApp.resolverRutaDb(null, props("db.ruta" to "~/Sync/gastos"), home)
        assertEquals(File(File(File(home, "Sync"), "gastos"), "control_gastos.db"), ruta)
    }

    @Test
    fun carpetaExistenteConPuntoSeTrataComoCarpeta() {
        val dir = Files.createTempDirectory("sync.d").toFile()
        try {
            val ruta = ConfiguracionApp.resolverRutaDb(dir.absolutePath, props(), home)
            assertEquals(File(dir, "control_gastos.db"), ruta)
        } finally {
            dir.delete()
        }
    }
}
