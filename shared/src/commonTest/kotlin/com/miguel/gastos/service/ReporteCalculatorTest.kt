package com.miguel.gastos.service

import com.miguel.gastos.model.GastoFijo
import com.miguel.gastos.model.GastoOcio
import com.miguel.gastos.model.GastoVariable
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class ReporteCalculatorTest {

    private val calc = ReporteCalculator()

    private val gastos = listOf(
        GastoFijo("Alquiler", 800.0, LocalDate(2026, 10, 1), 1),
        GastoVariable("Super", 120.5, LocalDate(2026, 10, 15), "Alimentos"),
        GastoOcio("Cine", 15.0, LocalDate(2026, 10, 31), true),
        GastoOcio("Concierto", 60.0, LocalDate(2026, 11, 1), false),
    )

    @Test
    fun totalGeneralSumaTodo() {
        assertEquals(995.5, calc.totalGeneral(gastos), 0.0001)
        assertEquals(0.0, calc.totalGeneral(emptyList()))
    }

    @Test
    fun totalPorTipoSoloSumaEseTipo() {
        assertEquals(800.0, calc.totalPorTipo(gastos, GastoTipo.FIJO), 0.0001)
        assertEquals(120.5, calc.totalPorTipo(gastos, GastoTipo.VARIABLE), 0.0001)
        assertEquals(75.0, calc.totalPorTipo(gastos, GastoTipo.OCIO), 0.0001)
    }

    @Test
    fun filtrarPorPeriodoEsInclusivo() {
        val octubre = calc.filtrarPorPeriodo(gastos, LocalDate(2026, 10, 1), LocalDate(2026, 10, 31))
        assertEquals(listOf("Alquiler", "Super", "Cine"), octubre.map { it.descripcion })
    }

    @Test
    fun formatearFechaUsaDdMmYyyy() {
        assertEquals("05/03/2026", calc.formatearFecha(LocalDate(2026, 3, 5)))
        assertEquals("31/12/1999", calc.formatearFecha(LocalDate(1999, 12, 31)))
    }

    @Test
    fun convertirADtoIncluyeDetallePorTipo() {
        val dtos = calc.convertirADTO(gastos)
        assertEquals(4, dtos.size)
        assertEquals("Día de pago: 1", dtos[0].detalle)
        assertEquals("Alimentos", dtos[1].detalle)
        assertEquals("Recurrente", dtos[2].detalle)
        assertEquals("Única vez", dtos[3].detalle)
        assertEquals("FIJO", dtos[0].tipo)
        assertEquals("01/10/2026", dtos[0].fecha)
    }
}
