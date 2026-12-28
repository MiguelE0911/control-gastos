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
}
