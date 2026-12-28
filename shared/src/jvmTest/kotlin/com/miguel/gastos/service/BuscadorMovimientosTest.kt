package com.miguel.gastos.service

import com.miguel.gastos.data.DatosPrueba
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BuscadorMovimientosTest {

    private val d = DatosPrueba()
    private val ayer = d.dia.minus(1, DateTimeUnit.DAY)
    private val cafe = d.bd.movimientos.insertar(d.gasto(1, d.cafe).copy(nota = "Reunión con ÑANDÚ", etiqueta = "UTP"))
    private val comida = d.bd.movimientos.insertar(d.gasto(2, fecha = ayer).copy(descripcion = "Pizza"))
    private val paso = d.bd.movimientos.insertar(d.transferencia(3).copy(fecha = LocalDate(2026, 1, 5)))

    private fun buscar(filtro: FiltroMovimientos) = d.bd.buscador.buscar(filtro).map { it.id }

    @Test
    fun porTextoSinAcentosNiMayusculas() {
        assertEquals(listOf(cafe), buscar(FiltroMovimientos("reunion nandu")))
        assertEquals(listOf(cafe), buscar(FiltroMovimientos("CAFÉ utp")))
        assertEquals(listOf(comida), buscar(FiltroMovimientos("pizz")))
        assertEquals(listOf(paso), buscar(FiltroMovimientos("efectivo")))
        assertEquals(listOf(cafe, comida), buscar(FiltroMovimientos("comida")))
        assertEquals(emptyList(), buscar(FiltroMovimientos("pizza utp")))
    }

    @Test
    fun porCadaFiltro() {
        assertEquals(listOf(paso), buscar(FiltroMovimientos(cuentaId = d.efectivo)))
        assertEquals(listOf(cafe, comida), buscar(FiltroMovimientos(categoriaId = d.comida)))
        assertEquals(listOf(cafe), buscar(FiltroMovimientos(categoriaId = d.cafe)))
        assertEquals(listOf(cafe), buscar(FiltroMovimientos(etiqueta = "UTP")))
        assertEquals(listOf(cafe), buscar(FiltroMovimientos(desde = d.dia, hasta = d.dia)))
        assertEquals(listOf(comida, paso), buscar(FiltroMovimientos(hasta = ayer)))
        assertEquals(listOf(comida), buscar(FiltroMovimientos("pizza", cuentaId = d.banco, desde = ayer)))
    }

    @Test
    fun reconoceElFiltroVacio() {
        assertTrue(FiltroMovimientos(" ").vacio)
        assertFalse(FiltroMovimientos("a").vacio)
        assertFalse(FiltroMovimientos(etiqueta = "UTP").vacio)
    }
}
