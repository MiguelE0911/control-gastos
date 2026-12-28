package com.miguel.gastos.service

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class PeriodoTest {

    @Test
    fun mesCompletoYDesplazamiento() {
        val febrero = Periodo.mesDe(LocalDate(2028, 2, 10))
        assertEquals(Periodo(LocalDate(2028, 2, 1), LocalDate(2028, 2, 29)), febrero)
        assertEquals(Periodo.mesDe(LocalDate(2027, 12, 31)), febrero.desplazarMeses(-2))
        assertEquals(LocalDate(2028, 3, 31), febrero.desplazarMeses(1).hasta)
    }

    @Test
    fun semanasDeLunesADomingo() {
        // Diciembre de 2026 empieza en martes y termina en jueves.
        val semanas = Periodo.mesDe(LocalDate(2026, 12, 1)).semanas()
        assertEquals(5, semanas.size)
        assertEquals(listOf(null, 1, 2, 3, 4, 5, 6), semanas.first().map { it?.day })
        assertEquals(listOf(28, 29, 30, 31, null, null, null), semanas.last().map { it?.day })
        assertEquals(4, Periodo.mesDe(LocalDate(2027, 2, 1)).semanas().size)
    }
}
