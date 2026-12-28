package com.miguel.gastos.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CalculadoraTest {

    @Test
    fun evalua() {
        mapOf(
            "12.50" to 1250L, "1+2×3" to 700L, "10÷4" to 250L, "10÷3×3" to 1000L, "20÷3" to 667L, "5−7.25" to -225L,
            "2−20÷3" to -467L, "12+" to 1200L, "0.1+0.2" to 30L, "100−10−5" to 8500L, "12.+1" to 1300L, "1.15×0.5" to 58L,
        ).forEach { (texto, esperado) -> assertEquals(esperado, Calculadora.evaluar(texto), texto) }
    }

    @Test
    fun rechazaLoQueNoSePuedeCalcular() {
        listOf("", "+", "5÷0", "abc", "9999999999×9999999999×9999999999").forEach { assertNull(Calculadora.evaluar(it), it) }
    }

    @Test
    fun construyeElTextoTeclaATecla() {
        fun teclear(teclas: String, inicial: String = "") = teclas.fold(inicial, Calculadora::pulsar)
        assertEquals("12.34", teclear("12.345"))
        assertEquals("0.5", teclear(".5"))
        assertEquals("7", teclear("07"))
        assertEquals("1.5", teclear("1..5"))
        assertEquals("8×2", teclear("+8+×2"))
        assertEquals("8", teclear("8×⌫"))
        assertEquals("", teclear("⌫"))
    }
}
