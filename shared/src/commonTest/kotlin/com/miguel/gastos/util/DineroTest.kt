package com.miguel.gastos.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DineroTest {

    @Test
    fun parseaFormatosHabituales() {
        val casos = mapOf(
            "12" to 1200L, "12.5" to 1250L, "12,50" to 1250L, ".5" to 50L, "0.05" to 5L,
            "1,234.56" to 123456L, "1,234" to 123400L, " 7 " to 700L, "-3.10" to -310L,
        )
        casos.forEach { (texto, esperado) -> assertEquals(esperado, Dinero.parsear(texto), texto) }
    }

    @Test
    fun rechazaTextosInvalidos() {
        listOf("", "-", ".", "abc", "1.234", "1.2.3", "12.345", "1,23,456", "99999999999999999999")
            .forEach { assertNull(Dinero.parsear(it), it) }
    }

    @Test
    fun formatea() {
        assertEquals("$1,234,567.05", Dinero.formatear(123456705, "USD"))
        assertEquals("-$0.05", Dinero.formatear(-5, "USD"))
        assertEquals("EUR 999.00", Dinero.formatear(99900, "EUR"))
        assertEquals("-1234.50", Dinero.aTexto(-123450))
        assertEquals("0.00", Dinero.aTexto(0))
    }
}
