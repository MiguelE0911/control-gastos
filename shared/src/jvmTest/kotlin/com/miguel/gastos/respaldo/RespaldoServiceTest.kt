package com.miguel.gastos.respaldo

import com.miguel.gastos.data.BaseDatos
import com.miguel.gastos.data.DatosPrueba
import com.miguel.gastos.data.DriverFactory
import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.TipoCategoria
import kotlinx.datetime.LocalTime
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RespaldoServiceTest {

    private val d = DatosPrueba().apply {
        bd.movimientos.insertar(gasto(1_050, cafe).copy(hora = LocalTime(8, 0), nota = "Pan, \"queso\"\ny ñame 🧀"))
        listOf(ingreso(5_000), transferencia(2_000), ajuste(-300)).forEach(bd.movimientos::insertar)
        bd.configuracion.guardar("tema", "oscuro")
        bd.presupuestos.definir(comida, 20_000, "2026-11")
        bd.presupuestos.definir(null, 90_000, "2026-12")
    }
    private val original = d.bd.respaldo.exportarJson()

    @Test
    fun restaurarDejaLosMismosDatos() {
        // La subcategoría queda antes que su padre en el orden de la lista, y todo se usa archivado.
        d.bd.categorias.reordenar(listOf(d.cafe, d.comida))
        d.bd.categorias.archivar(d.comida)
        d.bd.cuentas.archivar(d.banco)
        val json = d.bd.respaldo.exportarJson()

        val otra = DatosPrueba().bd
        val leido = otra.respaldo.leer("\uFEFF$json")
        assertEquals(2 to 4, leido.numeroCuentas to leido.numeroMovimientos)
        otra.respaldo.restaurar(leido)

        assertEquals(json, otra.respaldo.exportarJson())
        assertEquals(d.bd.movimientos.listarTodos(), otra.movimientos.listarTodos())
        assertEquals(d.bd.saldos.saldos(d.dia), otra.saldos.saldos(d.dia))
        assertEquals("oscuro", otra.configuracion.obtener("tema"))
    }

    @Test
    fun indicaElRegistroConError() {
        fun error(viejo: String, nuevo: String): String {
            assertTrue(viejo in original, viejo)
            return assertFailsWith<FormatoRespaldoException> { d.bd.respaldo.leer(original.replaceFirst(viejo, nuevo)) }.message!!
        }
        assertTrue("Versión" in error("\"version\": 2", "\"version\": 1"))
        assertTrue("Versión" in error("\"version\": 2", "\"version\": 3"))
        assertTrue(error("2026-12-10", "2026-13-40").startsWith("Movimiento 1: fecha"))
        assertTrue(error("08:00:00", "25:00:00").contains("hora"))
        assertTrue(error("\"cuentaDestinoId\": ${d.efectivo}", "\"cuentaDestinoId\": 99").contains("destino"))
        assertTrue(error("\"grupoId\": ${d.grupo}", "\"grupoId\": 99").startsWith("Cuenta 1"))
        assertTrue(error("\"padreId\": ${d.comida}", "\"padreId\": 99").startsWith("Categoría 3"))
        assertTrue(error("\"Efectivo\"", "\"Banco\"").contains("repetido"))
        assertTrue(error("\"desdeMes\": \"2026-11\"", "\"desdeMes\": \"2026-13\"").startsWith("Presupuesto 1"))
        assertTrue(error("\"AJUSTE\"", "\"OTRO\"").contains("OTRO"))
        listOf("", "hola", "{}", "[]").forEach { texto ->
            assertFailsWith<FormatoRespaldoException>(texto) { d.bd.respaldo.leer(texto) }
        }
        assertEquals(original, d.bd.respaldo.exportarJson())
    }

    @Test
    fun siFallaAMitadNoCambiaNada() {
        // Datos que se saltan la validación para provocar el error dentro de la transacción.
        val huerfana = Categoria(TipoCategoria.GASTO, "X", padreId = 99, id = 1)
        val malo = RespaldoLeido(emptyList(), emptyList(), listOf(huerfana), emptyList(), emptyMap())
        assertFails { d.bd.respaldo.restaurar(malo) }
        assertEquals(original, d.bd.respaldo.exportarJson())
    }

    @Test
    fun aceptaRespaldosSinPresupuestos() {
        val anterior = original.replace(Regex(",\\s*\"presupuestos\": \\[.*?\\]", RegexOption.DOT_MATCHES_ALL), "")
        assertTrue("presupuestos" !in anterior)
        d.bd.respaldo.restaurar(d.bd.respaldo.leer(anterior))
        assertTrue(d.bd.presupuestos.vigentes("2026-12").isEmpty())
    }

    @Test
    fun exportaCsv() {
        val csv = d.bd.respaldo.exportarCsv()
        assertTrue(csv.startsWith("fecha,hora,tipo,cuenta,"))
        assertTrue("2026-12-10,08:00:00,GASTO,Banco,,Comida,Café,10.50,USD,\"Pan, \"\"queso\"\"\ny ñame 🧀\",," in csv)
        assertTrue("2026-12-10,,TRANSFERENCIA,Banco,Efectivo,,,20.00,USD,,," in csv)
        assertTrue("2026-12-10,,AJUSTE,Efectivo,,,,-3.00,USD,,," in csv)
    }

    @Test
    fun laCopiaDelArchivoIncluyeElWal() {
        val carpeta = kotlin.io.path.createTempDirectory("finanzas").toFile()
        try {
            val archivo = File(carpeta, "a.db")
            val driver = DriverFactory.enArchivo(archivo)
            driver.executeQuery(null, "PRAGMA journal_mode = WAL", { app.cash.sqldelight.db.QueryResult.Value(it.next().value) }, 0)
            val bd = BaseDatos(driver)
            bd.respaldo.restaurar(bd.respaldo.leer(original))
            val copia = File(carpeta, "b.db")
            bd.copiarArchivo { archivo.copyTo(copia) }
            driver.close()

            val driverCopia = DriverFactory.enArchivo(copia)
            assertEquals(original, BaseDatos(driverCopia).respaldo.exportarJson())
            driverCopia.close()
        } finally {
            carpeta.deleteRecursively()
        }
    }
}
