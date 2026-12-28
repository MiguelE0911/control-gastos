package com.miguel.gastos.respaldo

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class RotacionRespaldosTest {

    private fun nombre(dia: Int) = RotacionRespaldos.nombre(LocalDate(2026, 12, dia), LocalTime(8, 5))

    @Test
    fun conservaLosMasRecientes() {
        assertEquals("finanzas_auto_2026-12-03_080500.json", nombre(3))
        assertEquals(listOf(nombre(2), nombre(1)), RotacionRespaldos.sobrantes(listOf(nombre(2), nombre(4), nombre(1), nombre(3)), 2))
        assertEquals(emptyList(), RotacionRespaldos.sobrantes(listOf(nombre(1)), 0))
    }

    @Test
    fun noTocaOtrosArchivos() {
        val ajenos = listOf("finanzas_2026-12-01.json", "foto.jpg", "copia ${nombre(1)}", "${nombre(1)}.bak")
        assertEquals(emptyList(), RotacionRespaldos.sobrantes(ajenos + nombre(5), 1))
    }
}
