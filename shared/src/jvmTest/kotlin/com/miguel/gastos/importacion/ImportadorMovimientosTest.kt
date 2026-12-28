package com.miguel.gastos.importacion

import com.miguel.gastos.data.DatosPrueba
import com.miguel.gastos.model.TipoMovimiento
import kotlinx.datetime.LocalDate
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ImportadorMovimientosTest {

    private val d = DatosPrueba()
    private val bd = d.bd
    private val hoja = hojaPrueba(
        filaPrueba("Gasto", "🍽️ Comida", "10.00", sub = "Café"),
        filaPrueba("Gasto", "🎬 Ocio", "5.00", cuenta = "banco"),
        filaPrueba("Gasto", "🎬 Ocio", "5.00", cuenta = "banco"),
        filaPrueba("Dinero gastado", "Efectivo", "20.00"),
        filaPrueba("Ingreso", "Modificar saldo", "100.00", fecha = "2026-08-01 08:00:00"),
    )
    private val archivo = ArchivoImportado.leer(hoja)
    private val destinos = mapOf("Ahorros" to DestinoCuenta.Nueva("Mis ahorros", d.grupo))

    @Test
    fun vistaPrevia() {
        val vista = bd.importador.vistaPrevia(archivo)
        assertEquals(
            mapOf(TipoMovimiento.GASTO to 3, TipoMovimiento.TRANSFERENCIA to 1, TipoMovimiento.AJUSTE to 1), vista.porTipo,
        )
        assertEquals(LocalDate(2026, 8, 1) to LocalDate(2026, 8, 31), vista.desde to vista.hasta)
        assertEquals(
            listOf(
                CuentaArchivo("Ahorros", "USD", null), CuentaArchivo("banco", "USD", d.banco),
                CuentaArchivo("Efectivo", "USD", d.efectivo),
            ),
            vista.cuentas,
        )
        assertEquals(listOf("Ocio"), vista.categoriasNuevas)
        assertEquals(0, vista.repetidos)
    }

    @Test
    fun importaYNoDuplica() {
        assertEquals(ResultadoImportacion(5, 0), bd.importador.importar(archivo, destinos))
        val ahorros = bd.cuentas.listarTodas().single { it.nombre == "Mis ahorros" }
        assertEquals(
            mapOf(d.banco to 9_000L, d.efectivo to 2_000L, ahorros.id to 7_000L), bd.saldos.saldos(LocalDate(2026, 12, 31)),
        )
        val ocio = bd.categorias.listarTodas().single { it.nombre == "Ocio" }
        assertEquals("🎬", ocio.emoji)
        assertTrue(bd.movimientos.listarTodos().any { it.categoriaId == d.cafe })

        // Cambios posteriores del usuario: renombrar la cuenta y fusionar la categoría.
        bd.cuentas.actualizar(ahorros.copy(nombre = "Otro nombre"))
        bd.categorias.fusionar(ocio.id, d.comida)
        assertEquals(5, bd.importador.vistaPrevia(archivo).repetidos)
        assertEquals(ResultadoImportacion(0, 5), bd.importador.importar(archivo, emptyMap()))

        // Una tercera compra idéntica sí es nueva.
        val conOtra = ArchivoImportado.leer(hojaPrueba(*(hoja.drop(1).map { it.celdas } + listOf(hoja[2].celdas)).toTypedArray()))
        assertEquals(ResultadoImportacion(1, 5), bd.importador.importar(conOtra, emptyMap()))
    }

    @Test
    fun siAlgoFallaNoCambiaNada() {
        val antes = bd.respaldo.exportarJson()
        assertFailsWith<ImportacionException> { bd.importador.importar(archivo, emptyMap()) }
        // "Ahorros" y "Efectivo" terminarían siendo la misma cuenta.
        val mismo = mapOf("Ahorros" to DestinoCuenta.Existente(d.efectivo))
        assertTrue(assertFailsWith<ImportacionException> { bd.importador.importar(archivo, mismo) }.message!!.startsWith("Fila 5"))
        val euros = ArchivoImportado.leer(hojaPrueba(filaPrueba("Gasto", "X", cuenta = "Banco", moneda = "EUR")))
        assertFailsWith<ImportacionException> { bd.importador.importar(euros, emptyMap()) }
        assertEquals(antes, bd.respaldo.exportarJson())
    }

    @Test
    fun leeUnXlsx() {
        val textos = """<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
            <si><t>Fecha</t></si><si><r><t>🍔 Co</t></r><r><t xml:space="preserve">mida &amp; más</t></r><rPh><t>no</t></rPh></si></sst>"""
        val hoja = """<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>
            <row r="1"><c r="A1" t="s"><v>0</v></c><c r="C1" t="s"><v>1</v></c></row>
            <row r="4"><c r="A4"><v>46265.471875</v></c><c r="AA4" t="inlineStr"><is><t>fin</t></is></c></row>
            </sheetData></worksheet>"""
        val filas = LectorXlsx.leer(zip("xl/sharedStrings.xml" to textos, "xl/worksheets/sheet1.xml" to hoja))
        assertEquals(FilaHoja(1, listOf("Fecha", null, "🍔 Comida & más")), filas[0])
        assertEquals(4, filas[1].numero)
        assertEquals("46265.471875", filas[1].celdas[0])
        assertEquals("fin", filas[1].celdas[26])
    }

    @Test
    fun rechazaArchivosQueNoSonXlsx() {
        assertFailsWith<ImportacionException> { LectorXlsx.leer(ByteArrayInputStream("hola".toByteArray())) }
        assertFailsWith<ImportacionException> { LectorXlsx.leer(zip("otro.txt" to "x")) }
        assertFailsWith<ImportacionException> { LectorXlsx.leer(zip("xl/worksheets/sheet1.xml" to "<worksheet><row>")) }
    }

    private fun zip(vararg partes: Pair<String, String>) = ByteArrayOutputStream().also { salida ->
        ZipOutputStream(salida).use { zip ->
            partes.forEach { (nombre, texto) -> zip.putNextEntry(ZipEntry(nombre)); zip.write(texto.toByteArray()) }
        }
    }.toByteArray().let(::ByteArrayInputStream)
}
