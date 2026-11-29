package com.miguel.gastos.respaldo

import com.miguel.gastos.model.Gasto
import com.miguel.gastos.model.GastoFijo
import com.miguel.gastos.model.GastoOcio
import com.miguel.gastos.model.GastoVariable
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RespaldoServiceTest {

    private val servicio = RespaldoService()

    private val gastos: List<Gasto> = listOf(
        GastoFijo("Alquiler", 800.0, LocalDate(2026, 11, 1), 5, id = 10),
        GastoVariable("Café, pan y \"bollería\"", 12.75, LocalDate(2026, 11, 2), "Alimentación", id = 11),
        GastoOcio("Cine\nconcierto", 25_000_000.5, LocalDate(2024, 2, 29), true, id = 12),
        GastoOcio("Libro", 9.99, LocalDate(2026, 1, 1), false, id = 13),
    )

    /** Compara por contenido (sin `id`). */
    private fun resumen(lista: List<Gasto>) = lista.map {
        listOf(it.tipoGasto, it.descripcion, it.monto, it.fecha, it.detalle)
    }

    @Test
    fun roundtripJsonConservaLosTresTipos() {
        val texto = servicio.exportarJson(gastos)
        val importados = servicio.importar(texto)
        assertEquals(resumen(gastos), resumen(importados))
        assertTrue(importados.all { it.id == 0 }, "Los importados no deben conservar el id")
        assertTrue("\"version\": 1" in texto)
    }

    @Test
    fun roundtripCsvConComasComillasSaltosYAcentos() {
        val texto = servicio.exportarCsv(gastos)
        assertTrue(texto.startsWith("tipo,descripcion,monto,fecha,dia_pago,subcategoria,es_recurrente\n"))
        assertTrue("25000000.50" in texto, "El monto no debe usar notación científica: $texto")
        assertEquals(resumen(gastos), resumen(servicio.importar(texto)))
    }

    @Test
    fun exportarSegunFormato() {
        assertEquals(servicio.exportarJson(gastos), servicio.exportar(gastos, FormatoRespaldo.JSON))
        assertEquals(servicio.exportarCsv(gastos), servicio.exportar(gastos, FormatoRespaldo.CSV))
    }

    @Test
    fun detectaFormatoYToleraBom() {
        assertEquals(FormatoRespaldo.JSON, servicio.detectarFormato("﻿  {\"gastos\": []}"))
        assertEquals(FormatoRespaldo.CSV, servicio.detectarFormato("tipo,descripcion,monto,fecha"))
        val csvConBom = "﻿" + servicio.exportarCsv(gastos)
        assertEquals(gastos.size, servicio.importar(csvConBom).size)
    }

    @Test
    fun csvAceptaCrlfColumnasReordenadasYLineasVacias() {
        val csv = "fecha,monto,descripcion,tipo,subcategoria\r\n" +
            "2026-11-03,\"4,5\",Bus,VARIABLE,Transporte\r\n" +
            "\r\n" +
            "2026-11-04,10,Taxi,VARIABLE,\r\n"
        val lista = servicio.importar(csv)
        assertEquals(2, lista.size)
        val bus = lista[0] as GastoVariable
        assertEquals(4.5, bus.monto)
        assertEquals("Transporte", bus.subcategoria)
        assertEquals("", (lista[1] as GastoVariable).subcategoria)
    }

    @Test
    fun jsonSinCamposOpcionalesUsaValoresPorDefecto() {
        val json = """{"gastos":[{"tipo":"ocio","descripcion":"Bar","monto":7.0,"fecha":"2026-11-05"}]}"""
        val ocio = servicio.importar(json).single() as GastoOcio
        assertEquals(false, ocio.esRecurrente)
    }

    @Test
    fun errorCsvIndicaLaLinea() {
        val csv = "tipo,descripcion,monto,fecha,dia_pago\n" +
            "FIJO,Luz,30,2026-11-01,3\n" +
            "\"FIJO\",\"Agua\nfría\",20,2026-11-01,4\n" +
            "FIJO,Gas,abc,2026-11-01,5\n"
        val e = assertFailsWith<FormatoRespaldoException> { servicio.importar(csv) }
        assertTrue(e.message!!.startsWith("Línea 5"), e.message)
        assertTrue("monto" in e.message!!)
    }

    @Test
    fun erroresDeContenido() {
        val cab = "tipo,descripcion,monto,fecha,dia_pago\n"
        fun falla(csv: String, fragmento: String) {
            val e = assertFailsWith<FormatoRespaldoException> { servicio.importar(csv) }
            assertTrue(fragmento in e.message!!, "'${e.message}' no contiene '$fragmento'")
        }
        falla(cab + "PRESTAMO,X,1,2026-11-01,\n", "tipo de gasto desconocido")
        falla(cab + "OCIO,X,1,2026-13-01,\n", "fecha inválida")
        falla(cab + "FIJO,X,1,2026-11-01,\n", "día de pago")
        falla(cab + "OCIO,X,1\n", "se esperaban 5 columnas")
        falla("tipo,descripcion,fecha\nOCIO,X,2026-11-01\n", "falta la columna 'monto'")
        falla(cab + "OCIO,\"sin cerrar,1,2026-11-01,\n", "comillas sin cerrar")
        falla("   \n", "vacío")
        falla("{\"gastos\": [{\"tipo\": \"OCIO\"}]}", "JSON inválido")
        falla("{\"version\": 99, \"gastos\": []}", "no soportada")
        falla("""{"gastos":[{"tipo":"FIJO","descripcion":"A","monto":1,"fecha":"2026-11-01","diaPago":1},""" +
            """{"tipo":"X","descripcion":"B","monto":1,"fecha":"2026-11-01"}]}""", "Registro 2")
    }
}
