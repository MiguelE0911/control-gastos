package com.miguel.gastos.data

import com.miguel.gastos.model.Comportamiento
import com.miguel.gastos.model.Cuenta
import com.miguel.gastos.model.Frecuencia
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.Plantilla
import com.miguel.gastos.model.Recurrente
import com.miguel.gastos.model.ReglaException
import com.miguel.gastos.model.TipoMovimiento
import com.miguel.gastos.service.Periodo
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AutomatizacionTest {

    private val d = DatosPrueba()
    private val bd = d.bd
    private fun regla(inicio: LocalDate, frecuencia: Frecuencia = Frecuencia.MENSUAL, nota: String? = "Renta") =
        Recurrente(d.gasto(500, fecha = inicio).copy(nota = nota), frecuencia)
    private fun fechas() = bd.movimientos.listarTodos().map { it.fecha.toString() }.reversed()

    @Test
    fun generaTodoLoPendienteUnaSolaVez() {
        val id = bd.recurrentes.insertar(regla(LocalDate(2026, 10, 31)))
        val hoy = LocalDate(2027, 3, 31)
        assertEquals(6, bd.recurrentes.generarPendientes(hoy).generados)
        assertEquals(listOf("2026-10-31", "2026-11-30", "2026-12-31", "2027-01-31", "2027-02-28", "2027-03-31"), fechas())
        assertTrue(bd.movimientos.listarTodos().all { it.recurrenteId == id && it.nota == "Renta" })
        assertEquals(0, bd.recurrentes.generarPendientes(hoy).generados)
        assertEquals(LocalDate(2027, 4, 30), bd.recurrentes.buscarPorId(id)!!.proximaFecha)
    }

    @Test
    fun respetaIntervaloYFrecuencias() {
        bd.recurrentes.insertar(regla(LocalDate(2026, 12, 1), Frecuencia.SEMANAL).copy(intervalo = 2))
        bd.recurrentes.generarPendientes(LocalDate(2026, 12, 28))
        assertEquals(listOf("2026-12-01", "2026-12-15"), fechas())
        val bisiesto = DatosPrueba()
        bisiesto.bd.recurrentes.insertar(regla(LocalDate(2028, 2, 29), Frecuencia.ANUAL))
        bisiesto.bd.recurrentes.generarPendientes(LocalDate(2032, 3, 1))
        assertEquals(
            listOf("2028-02-29", "2029-02-28", "2030-02-28", "2031-02-28", "2032-02-29"),
            bisiesto.bd.movimientos.listarTodos().map { it.fecha.toString() }.reversed(),
        )
    }

    @Test
    fun lasCuotasSeNumeranYTerminan() {
        val id = bd.recurrentes.insertar(regla(LocalDate(2026, 1, 5)).copy(cuotasTotal = 3))
        bd.recurrentes.generarPendientes(LocalDate(2026, 2, 5))
        assertTrue(bd.recurrentes.generarPendientes(LocalDate(2027, 1, 1)).let { it.generados == 1 && !it.quedanActivos })
        assertEquals(listOf("Renta (3/3)", "Renta (2/3)", "Renta (1/3)"), bd.movimientos.listarTodos().map { it.nota })
        assertFalse(bd.recurrentes.buscarPorId(id)!!.activo)
        assertFailsWith<ReglaException> { bd.recurrentes.reanudar(id, LocalDate(2027, 1, 1)) }
    }

    @Test
    fun terminaEnLaFechaFinal() {
        bd.recurrentes.insertar(regla(LocalDate(2026, 1, 5)).copy(fechaFin = LocalDate(2026, 3, 5)))
        assertEquals(3, bd.recurrentes.generarPendientes(LocalDate(2026, 12, 1)).generados)
    }

    @Test
    fun pausaReanudaYEliminaSinTocarLoRegistrado() {
        val id = bd.recurrentes.insertar(regla(LocalDate(2026, 1, 5)))
        bd.recurrentes.generarPendientes(LocalDate(2026, 1, 5))
        bd.recurrentes.pausar(id)
        assertEquals(0, bd.recurrentes.generarPendientes(LocalDate(2026, 4, 10)).generados)
        bd.recurrentes.reanudar(id, LocalDate(2026, 4, 10))
        assertEquals(LocalDate(2026, 5, 5), bd.recurrentes.buscarPorId(id)!!.proximaFecha)
        bd.recurrentes.eliminar(id)
        assertNull(bd.movimientos.listarTodos().single().recurrenteId)
    }

    @Test
    fun editarSoloAfectaALosProximos() {
        val id = bd.recurrentes.insertar(regla(LocalDate(2026, 1, 31)))
        bd.recurrentes.generarPendientes(LocalDate(2026, 1, 31))
        val regla = bd.recurrentes.buscarPorId(id)!!
        // El formulario muestra la próxima fecha; sin cambiarla, se conserva el día 31 como referencia.
        bd.recurrentes.actualizar(regla.copy(movimiento = regla.movimiento.copy(montoCentavos = 900, fecha = regla.proximaFecha)))
        bd.recurrentes.generarPendientes(LocalDate(2026, 3, 31))
        assertEquals(listOf("2026-01-31", "2026-02-28", "2026-03-31"), fechas())
        assertEquals(listOf(900L, 900L, 500L), bd.movimientos.listarTodos().map { it.montoCentavos })

        val otra = bd.recurrentes.buscarPorId(id)!!
        bd.recurrentes.actualizar(otra.copy(movimiento = otra.movimiento.copy(fecha = LocalDate(2026, 4, 10))))
        bd.recurrentes.generarPendientes(LocalDate(2026, 5, 10))
        assertEquals(listOf("2026-04-10", "2026-05-10"), fechas().takeLast(2))
    }

    @Test
    fun seDetieneSiLaCuentaSeArchivo() {
        bd.recurrentes.insertar(regla(LocalDate(2026, 1, 5)))
        bd.cuentas.archivar(d.banco)
        val r = bd.recurrentes.generarPendientes(LocalDate(2026, 6, 1))
        assertEquals(0, r.generados)
        assertEquals(listOf("Renta: La cuenta está archivada."), r.pausados)
        assertTrue(bd.recurrentes.generarPendientes(LocalDate(2026, 6, 1)).pausados.isEmpty())
    }

    @Test
    fun rechazaReglasInvalidas() {
        val base = regla(LocalDate(2026, 1, 5))
        listOf(
            base.copy(intervalo = 0), base.copy(cuotasTotal = 0), base.copy(fechaFin = LocalDate(2026, 1, 4)),
            base.copy(cuotasTotal = 2, fechaFin = LocalDate(2027, 1, 1)), base.copy(movimiento = d.ajuste(5)),
            base.copy(movimiento = d.gasto(0)),
        ).forEach { assertFailsWith<ReglaException> { bd.recurrentes.insertar(it) } }
    }

    @Test
    fun cuentasYCategoriasEnUso() {
        bd.recurrentes.insertar(regla(LocalDate(2030, 1, 5)))
        val plantilla = Plantilla("Almuerzo", TipoMovimiento.TRANSFERENCIA, 5, d.banco, d.efectivo)
        bd.plantillas.insertar(plantilla)
        assertFailsWith<ReglaException> { bd.cuentas.eliminar(d.banco) }
        assertFailsWith<ReglaException> { bd.categorias.eliminar(d.comida) }
        bd.cuentas.eliminar(d.efectivo)
        assertEquals(d.banco to null, bd.plantillas.listarTodas().single().let { it.cuentaId to it.cuentaDestinoId })
    }

    @Test
    fun plantillas() {
        val a = bd.plantillas.insertar(Plantilla(" Café ", TipoMovimiento.GASTO, nota = " "))
        val b = bd.plantillas.insertar(Plantilla("Bus", TipoMovimiento.GASTO, 35, d.banco, categoriaId = d.comida))
        assertNull(bd.plantillas.listarTodas().first().nota)
        bd.plantillas.reordenar(listOf(b, a)); bd.plantillas.renombrar(a, "Cafecito")
        assertEquals(listOf("Bus", "Cafecito"), bd.plantillas.listarTodas().map { it.nombre })
        assertFailsWith<ReglaException> { bd.plantillas.insertar(Plantilla(" ", TipoMovimiento.GASTO)) }
        bd.plantillas.eliminar(b)
        assertEquals(1, bd.plantillas.listarTodas().size)
    }

    @Test
    fun elRespaldoLosConserva() {
        bd.recurrentes.insertar(regla(LocalDate(2026, 11, 30)).copy(cuotasTotal = 5))
        bd.recurrentes.generarPendientes(LocalDate(2026, 12, 31))
        bd.plantillas.insertar(Plantilla("Bus", TipoMovimiento.GASTO, 35, d.banco, categoriaId = d.comida))
        val json = bd.respaldo.exportarJson()
        val otra = DatosPrueba().bd
        otra.respaldo.restaurar(otra.respaldo.leer(json))
        assertEquals(json, otra.respaldo.exportarJson())
        assertEquals(bd.recurrentes.listarTodos(), otra.recurrentes.listarTodos())
        assertEquals(0, otra.recurrentes.generarPendientes(LocalDate(2026, 12, 31)).generados)
    }

    // ---------------------------------------------------------------- Tarjetas

    private fun tarjeta(corte: Int?, pago: Int?): Cuenta {
        val id = bd.cuentas.insertar(Cuenta(d.grupo, "Visa", "USD", Comportamiento.TARJETA_CREDITO, diaCorte = corte, diaPago = pago))
        return bd.cuentas.buscarPorId(id)!!
    }
    private fun compra(c: Cuenta, monto: Long, fecha: LocalDate) =
        bd.movimientos.insertar(Movimiento(TipoMovimiento.GASTO, fecha, monto, c.id, categoriaId = d.comida))
    private fun pago(c: Cuenta, monto: Long, fecha: LocalDate) =
        bd.movimientos.insertar(Movimiento(TipoMovimiento.TRANSFERENCIA, fecha, monto, d.banco, cuentaDestinoId = c.id))

    @Test
    fun cicloDeTarjeta() {
        val visa = tarjeta(20, 5)
        compra(visa, 1_000, LocalDate(2026, 11, 10)); compra(visa, 300, LocalDate(2026, 11, 20)); compra(visa, 40, LocalDate(2026, 11, 21))
        val hoy = LocalDate(2026, 12, 1)
        val antes = bd.tarjetas.ciclo(visa, hoy)!!
        assertEquals(Periodo(LocalDate(2026, 11, 21), LocalDate(2026, 12, 20)), antes.ciclo)
        assertEquals(listOf(40L, 1_300L), listOf(antes.gastoCiclo, antes.porPagar))
        assertEquals(LocalDate(2026, 12, 5), antes.fechaPago)

        pago(visa, 1_000, LocalDate(2026, 11, 30))
        assertEquals(300, bd.tarjetas.ciclo(visa, hoy)!!.porPagar)
        pago(visa, 500, hoy)
        assertEquals(0, bd.tarjetas.ciclo(visa, hoy)!!.porPagar)

        // El día del corte todavía pertenece al ciclo que termina.
        assertEquals(LocalDate(2026, 12, 20), bd.tarjetas.ciclo(visa, LocalDate(2026, 12, 20))!!.ciclo.hasta)
        assertEquals(LocalDate(2027, 1, 20), bd.tarjetas.ciclo(visa, LocalDate(2026, 12, 21))!!.ciclo.hasta)
    }

    @Test
    fun cicloConCorteAFinDeMes() {
        val visa = tarjeta(31, 25)
        val c = bd.tarjetas.ciclo(visa, LocalDate(2027, 2, 10))!!
        assertEquals(Periodo(LocalDate(2027, 2, 1), LocalDate(2027, 2, 28)), c.ciclo)
        assertEquals(LocalDate(2027, 2, 25), c.fechaPago)
        assertNull(bd.tarjetas.ciclo(bd.cuentas.buscarPorId(d.banco)!!, d.dia))
    }
}
