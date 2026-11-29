package com.miguel.gastos.service

import com.miguel.gastos.model.GastoFijo
import com.miguel.gastos.model.GastoOcio
import com.miguel.gastos.model.GastoVariable
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FiltroGastosTest {

    private val filtro = FiltroGastos()

    private fun rango(periodo: PeriodoFiltro, hoy: LocalDate) = filtro.rangoDe(periodo, hoy)!!.let {
        it.start to it.endInclusive
    }

    @Test
    fun todoNoTieneRango() {
        assertNull(filtro.rangoDe(PeriodoFiltro.TODO, LocalDate(2026, 5, 10)))
    }

    @Test
    fun esteMesCubreMesesDe30Y31Dias() {
        assertEquals(LocalDate(2026, 4, 1) to LocalDate(2026, 4, 30), rango(PeriodoFiltro.ESTE_MES, LocalDate(2026, 4, 15)))
        assertEquals(LocalDate(2026, 12, 1) to LocalDate(2026, 12, 31), rango(PeriodoFiltro.ESTE_MES, LocalDate(2026, 12, 31)))
    }

    @Test
    fun febreroRespetaAniosBisiestos() {
        assertEquals(LocalDate(2028, 2, 1) to LocalDate(2028, 2, 29), rango(PeriodoFiltro.ESTE_MES, LocalDate(2028, 2, 3)))
        assertEquals(LocalDate(2026, 2, 1) to LocalDate(2026, 2, 28), rango(PeriodoFiltro.ESTE_MES, LocalDate(2026, 2, 3)))
        assertEquals(LocalDate(2028, 2, 1) to LocalDate(2028, 2, 29), rango(PeriodoFiltro.MES_ANTERIOR, LocalDate(2028, 3, 31)))
    }

    @Test
    fun mesAnteriorEnEneroEsDiciembreDelAnioPrevio() {
        assertEquals(LocalDate(2025, 12, 1) to LocalDate(2025, 12, 31), rango(PeriodoFiltro.MES_ANTERIOR, LocalDate(2026, 1, 20)))
    }

    @Test
    fun esteAnioVaDeEneroADiciembre() {
        assertEquals(LocalDate(2026, 1, 1) to LocalDate(2026, 12, 31), rango(PeriodoFiltro.ESTE_ANIO, LocalDate(2026, 7, 4)))
    }

    private val hoy = LocalDate(2026, 11, 15)
    private val gastos = listOf(
        GastoFijo("Alquiler", 800.0, LocalDate(2026, 11, 1), 1),
        GastoVariable("Supermercado", 120.5, LocalDate(2026, 11, 10), "Alimentos"),
        GastoVariable("SUPER chino", 20.0, LocalDate(2026, 10, 30), "Alimentos"),
        GastoOcio("Cine", 15.0, LocalDate(2025, 12, 31), false),
    )

    private fun filtrar(tipo: GastoTipo? = null, periodo: PeriodoFiltro = PeriodoFiltro.TODO, busqueda: String = "") =
        filtro.filtrar(gastos, tipo, periodo, busqueda, hoy).map { it.descripcion }

    @Test
    fun sinFiltrosDevuelveTodo() {
        assertEquals(gastos.map { it.descripcion }, filtrar())
    }

    @Test
    fun filtraPorTipo() {
        assertEquals(listOf("Supermercado", "SUPER chino"), filtrar(tipo = GastoTipo.VARIABLE))
        assertEquals(listOf("Cine"), filtrar(tipo = GastoTipo.OCIO))
    }

    @Test
    fun busquedaIgnoraMayusculasYEspacios() {
        assertEquals(listOf("Supermercado", "SUPER chino"), filtrar(busqueda = "  super "))
        assertEquals(emptyList(), filtrar(busqueda = "gasolina"))
    }

    @Test
    fun filtrosSeCombinan() {
        assertEquals(listOf("Supermercado"), filtrar(tipo = GastoTipo.VARIABLE, periodo = PeriodoFiltro.ESTE_MES, busqueda = "super"))
        assertEquals(listOf("SUPER chino"), filtrar(periodo = PeriodoFiltro.MES_ANTERIOR))
        assertEquals(listOf("Alquiler", "Supermercado", "SUPER chino"), filtrar(periodo = PeriodoFiltro.ESTE_ANIO))
    }
}
