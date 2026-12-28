package com.miguel.gastos.service

import com.miguel.gastos.data.DatosPrueba
import com.miguel.gastos.model.Categoria
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.ReglaException
import com.miguel.gastos.model.TipoCategoria
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EstadisticaServiceTest {

    private val d = DatosPrueba()
    private val bd = d.bd
    private val hoy = LocalDate(2026, 12, 10)
    private val diciembre = Periodo.mesDe(hoy)

    private fun gasto(monto: Long, mes: Int, dia: Int, categoria: Long = d.comida, etiqueta: String? = null) =
        bd.movimientos.insertar(d.gasto(monto, categoria, LocalDate(2026, mes, dia)).copy(etiqueta = etiqueta))

    @Test
    fun comparaUnMesEnCursoALaMismaFecha() {
        gasto(1_000, 12, 5); gasto(500, 12, 6, d.cafe)
        gasto(900, 11, 3); gasto(7_000, 11, 25)
        gasto(300, 10, 1)
        val e = bd.estadisticas.analizar(diciembre, hoy, "USD")
        assertTrue(e.enCurso)
        assertEquals(Totales(gastos = 900), e.anterior)
        val comida = e.gastos.single()
        assertEquals(1_500, comida.total)
        assertEquals(listOf(d.comida to 1_000L, d.cafe to 500L), comida.desglose)
        assertEquals(900, comida.mesAnterior)
        // Solo hay dos meses previos con historial.
        assertEquals((900 + 300) / 2L, comida.promedio)
        assertEquals(7_900, e.evolucion.first { it.mes == LocalDate(2026, 11, 1) }.totales.gastos)
    }

    @Test
    fun unMesCerradoComparaMesesCompletos() {
        gasto(900, 11, 3); gasto(7_000, 11, 25); gasto(300, 10, 30)
        val e = bd.estadisticas.analizar(Periodo.mesDe(LocalDate(2026, 11, 1)), hoy, "USD")
        assertEquals(300, e.gastos.single().mesAnterior)
        assertEquals(7_900 / 30L, e.gastoDiario)
        assertNull(e.proyeccion)
    }

    @Test
    fun proyectaElCierreYLaTasaDeAhorro() {
        gasto(1_000, 12, 5)
        assertEquals(100 to 3_100L, bd.estadisticas.analizar(diciembre, hoy, "USD").let { it.gastoDiario.toInt() to it.proyeccion })
        // Un gasto futuro no acelera el ritmo, pero la proyección nunca queda por debajo de lo registrado.
        gasto(9_000, 12, 28)
        val e = bd.estadisticas.analizar(diciembre, hoy, "USD")
        assertEquals(100L to 10_000L, e.gastoDiario to e.proyeccion)
        assertNull(e.tasaAhorro)
        bd.movimientos.insertar(d.ingreso(40_000))
        assertEquals(75, bd.estadisticas.analizar(diciembre, hoy, "USD").tasaAhorro)
    }

    @Test
    fun elPatrimonioCoincideConLosSaldos() {
        bd.cuentas.insertar(Cuenta(d.grupo, "Fuera", "USD", saldoInicialCentavos = 5, incluirEnTotal = false))
        gasto(1_000, 10, 5); gasto(500, 12, 6); gasto(99, 12, 25)
        bd.movimientos.insertar(d.transferencia(2_000)); bd.movimientos.insertar(d.ajuste(-300)); bd.movimientos.insertar(d.ingreso(70))
        val e = bd.estadisticas.analizar(diciembre, hoy, "USD")
        e.patrimonio.forEach {
            val fecha = minOf(Periodo.mesDe(it.mes).hasta, hoy)
            assertEquals(bd.saldos.patrimonio(fecha)["USD"], it.centavos, "${it.mes}")
        }
        assertEquals(6, e.patrimonio.size)
    }

    @Test
    fun filtraYSumaPorEtiqueta() {
        gasto(1_000, 12, 5, etiqueta = "UTP"); gasto(300, 12, 6, d.cafe, "UTP"); gasto(50, 12, 6, etiqueta = "Viaje"); gasto(7, 12, 7)
        val todo = bd.estadisticas.analizar(diciembre, hoy, "USD")
        assertEquals(listOf("UTP" to Totales(gastos = 1_300), "Viaje" to Totales(gastos = 50)), todo.porEtiqueta)
        assertEquals(1_357, todo.totales.gastos)
        assertEquals(1_300, bd.estadisticas.analizar(diciembre, hoy, "USD", "UTP").totales.gastos)
        assertTrue(bd.estadisticas.analizar(diciembre, hoy, "EUR").gastos.isEmpty())
    }

    @Test
    fun sinMovimientosNoFalla() {
        val e = bd.estadisticas.analizar(diciembre, hoy, "USD")
        assertEquals(0L to 0L, e.gastoDiario to e.proyeccion)
        assertEquals(6, e.evolucion.size)
    }

    @Test
    fun avanceDePresupuestos() {
        bd.presupuestos.definir(null, 10_000, "2026-11")
        bd.presupuestos.definir(d.comida, 1_000, "2026-11")
        gasto(500, 12, 1); gasto(300, 12, 2, d.cafe)
        fun avance() = bd.avancePresupuestos.avance(diciembre, "USD")
        assertEquals(listOf(null to 800L, d.comida to 800L), avance().map { it.presupuesto.categoriaId to it.gastado })
        assertEquals(listOf(NivelPresupuesto.NORMAL, NivelPresupuesto.AVISO), avance().map { it.nivel })
        gasto(200, 12, 3)
        assertEquals(NivelPresupuesto.AVISO, avance()[1].nivel)
        gasto(1, 12, 3)
        assertEquals(NivelPresupuesto.EXCEDIDO, avance()[1].nivel)
        assertEquals(-1, avance()[1].restante)
    }

    @Test
    fun losCambiosDePresupuestoNoAfectanMesesAnteriores() {
        fun comida(mes: String) = bd.presupuestos.vigentes(mes).singleOrNull()?.montoCentavos
        bd.presupuestos.definir(d.comida, 1_000, "2026-10")
        bd.presupuestos.definir(d.comida, 2_000, "2026-12")
        assertEquals(listOf(null, 1_000L, 1_000L, 2_000L), listOf("2026-09", "2026-10", "2026-11", "2026-12").map(::comida))
        bd.presupuestos.quitar(d.comida, "2026-12")
        assertEquals(listOf(1_000L, null), listOf("2026-11", "2027-01").map(::comida))
        assertFailsWith<ReglaException> { bd.presupuestos.definir(d.cafe, 1, "2026-12") }
        assertFailsWith<ReglaException> { bd.presupuestos.definir(d.sueldo, 1, "2026-12") }
        assertFailsWith<ReglaException> { bd.presupuestos.definir(null, 0, "2026-12") }
    }

    @Test
    fun fusionarTraspasaElPresupuestoSiElDestinoNoTiene() {
        val a = bd.categorias.insertar(Categoria(TipoCategoria.GASTO, "A"))
        val b = bd.categorias.insertar(Categoria(TipoCategoria.GASTO, "B"))
        val c = bd.categorias.insertar(Categoria(TipoCategoria.GASTO, "C"))
        bd.presupuestos.definir(a, 100, "2026-12"); bd.presupuestos.definir(c, 300, "2026-12")
        bd.categorias.fusionar(a, b)
        assertEquals(mapOf<Long?, Long>(b to 100L, c to 300L), bd.presupuestos.vigentes("2026-12").associate { it.categoriaId to it.montoCentavos })
        bd.categorias.fusionar(b, c)
        assertEquals(mapOf<Long?, Long>(c to 300L), bd.presupuestos.vigentes("2026-12").associate { it.categoriaId to it.montoCentavos })
        bd.categorias.eliminar(c)
        assertTrue(bd.presupuestos.vigentes("2026-12").isEmpty())
    }
}
