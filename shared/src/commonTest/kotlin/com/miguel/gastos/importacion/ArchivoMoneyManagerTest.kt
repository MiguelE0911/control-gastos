package com.miguel.gastos.importacion

import com.miguel.gastos.model.TipoMovimiento
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

val CABECERA_MM = listOf(
    "Fecha", "Cuenta", "Categoría", "Subcategorías", "Nota", "USD", "Ingreso/Gasto", "Etiqueta", "Descripción",
    "Importe", "Moneda", "Cuenta",
)

fun filaMM(
    tipo: String, categoria: String, importe: String = "25.28", fecha: String = "2026-08-31 11:19:30",
    cuenta: String = "Ahorros", sub: String? = null, nota: String? = null, moneda: String = "USD",
    etiqueta: String? = null, descripcion: String? = null,
) = listOf(fecha, cuenta, categoria, sub, nota, importe, tipo, etiqueta, descripcion, importe, moneda, importe)

fun hojaMM(vararg filas: List<String?>) =
    (listOf(CABECERA_MM) + filas).mapIndexed { i, celdas -> FilaHoja(i + 1, celdas) }

class ArchivoMoneyManagerTest {

    private fun leer(vararg filas: List<String?>) = ArchivoMoneyManager.leer(hojaMM(*filas)).movimientos
    private fun error(vararg filas: List<String?>) =
        assertFailsWith<ImportacionException> { ArchivoMoneyManager.leer(hojaMM(*filas)) }.message!!

    @Test
    fun interpretaGastosEIngresos() {
        val (gasto, ingreso) = leer(
            filaMM("Gasto", "🍔 Comida", sub = "☕ Café", nota = " Almuerzo ", etiqueta = "UTP", descripcion = "Menú\n"),
            filaMM("Ingreso", "Sueldo", "1,200.00"),
        )
        assertEquals(TipoMovimiento.GASTO, gasto.tipo)
        assertEquals(LocalDate(2026, 8, 31) to LocalTime(11, 19, 30), gasto.fecha to gasto.hora)
        assertEquals(2528, gasto.montoCentavos)
        assertEquals(NombreCategoria("Comida", "🍔"), gasto.categoria)
        assertEquals(NombreCategoria("Café", "☕"), gasto.subcategoria)
        assertEquals(listOf("Almuerzo", "UTP", "Menú"), listOf(gasto.nota, gasto.etiqueta, gasto.descripcion))
        assertEquals(TipoMovimiento.INGRESO to 120_000L, ingreso.tipo to ingreso.montoCentavos)
        assertNull(ingreso.subcategoria)
    }

    @Test
    fun interpretaTransferenciasYAjustes() {
        val (transferencia, sube, baja) = leer(
            filaMM("Dinero gastado", "Cash"), filaMM("Ingreso", "Modificar saldo"), filaMM("Gasto", "Modificar saldo"),
        )
        assertEquals(TipoMovimiento.TRANSFERENCIA to "Cash", transferencia.tipo to transferencia.cuentaDestino)
        assertNull(transferencia.categoria)
        assertEquals(TipoMovimiento.AJUSTE to 2528L, sube.tipo to sube.montoCentavos)
        assertEquals(TipoMovimiento.AJUSTE to -2528L, baja.tipo to baja.montoCentavos)
        assertNull(baja.categoria)
    }

    @Test
    fun interpretaNumerosDeExcel() {
        // 46265 es el 31/08/2026; 0.4718750 son las 11:19:30.
        val m = leer(filaMM("Gasto", "X", importe = "25.280000000000001", fecha = "46265.471875")).single()
        assertEquals(LocalDate(2026, 8, 31) to LocalTime(11, 19, 30), m.fecha to m.hora)
        assertEquals(2528, m.montoCentavos)
    }

    @Test
    fun separaSoloEmojisIniciales() {
        assertEquals(NombreCategoria("Casa", "🏠"), NombreCategoria.de("🏠Casa"))
        assertEquals(NombreCategoria("Familia", "👨‍👩‍👧"), NombreCategoria.de("👨‍👩‍👧 Familia"))
        assertEquals(NombreCategoria("(Otros)", null), NombreCategoria.de("(Otros)"))
        assertEquals(NombreCategoria("🍕", null), NombreCategoria.de("🍕"))
    }

    @Test
    fun indicaLaFilaConError() {
        val buena = filaMM("Gasto", "X")
        assertTrue(error(buena, filaMM("Reembolso", "X")).startsWith("Fila 3: tipo"))
        assertTrue("fecha" in error(filaMM("Gasto", "X", fecha = "ayer")))
        assertTrue("importe" in error(filaMM("Gasto", "X", importe = "1.234")))
        assertTrue("importe" in error(filaMM("Gasto", "X", importe = "0")))
        assertTrue("misma cuenta" in error(filaMM("Dinero gastado", "Ahorros")))
        assertTrue("dos monedas" in error(buena, filaMM("Gasto", "X", moneda = "EUR")))
        assertTrue("no contiene movimientos" in error())
    }

    @Test
    fun rechazaOtrasCabeceras() {
        val otra = listOf(FilaHoja(1, CABECERA_MM.map { if (it == "Importe") "Total" else it }), FilaHoja(2, filaMM("Gasto", "X")))
        assertFailsWith<ImportacionException> { ArchivoMoneyManager.leer(otra) }
        assertFailsWith<ImportacionException> { ArchivoMoneyManager.leer(emptyList()) }
        val otraBase = listOf(FilaHoja(1, CABECERA_MM.map { if (it == "USD") "EUR" else it }), FilaHoja(2, filaMM("Gasto", "X")))
        assertEquals(1, ArchivoMoneyManager.leer(otraBase).movimientos.size)
    }
}
