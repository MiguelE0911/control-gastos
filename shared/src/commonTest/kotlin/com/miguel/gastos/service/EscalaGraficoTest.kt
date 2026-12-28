package com.miguel.gastos.service

import kotlin.test.Test
import kotlin.test.assertEquals

class EscalaGraficoTest {

    @Test
    fun marcasRedondasQueCubrenLosValores() {
        assertEquals(listOf(0L, 50_000, 100_000, 150_000), EscalaGrafico.marcas(listOf(12_345, 123_456)))
        assertEquals(listOf(-20_000L, 0, 20_000, 40_000), EscalaGrafico.marcas(listOf(-15_000, 32_000)))
        assertEquals(listOf(-10L, -5, 0), EscalaGrafico.marcas(listOf(-10)))
        assertEquals(listOf(0L, 100), EscalaGrafico.marcas(emptyList()))
    }

    @Test
    fun importesCortos() {
        val casos = mapOf(0L to "0", 95_000L to "950", 150_000L to "1.5K", -2_000_000L to "-20K", 300_000_000L to "3M", 50L to "0.5")
        casos.forEach { (centavos, texto) -> assertEquals(texto, EscalaGrafico.corto(centavos)) }
    }
}
