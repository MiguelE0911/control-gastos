package com.miguel.gastos.service

import com.miguel.gastos.data.DatosPrueba
import com.miguel.gastos.data.insertarFila
import com.miguel.gastos.model.Movimiento
import com.miguel.gastos.model.TipoCategoria
import com.miguel.gastos.model.TipoMovimiento
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.measureTimedValue

/** Consultas de pantalla con 10.000 movimientos en unos 5 años. Los límites son amplios: detectan consultas sin índice. */
class RendimientoTest {

    @Test
    fun diezMilMovimientos() {
        val d = DatosPrueba()
        val hoy = LocalDate(2026, 12, 28)
        val azar = Random(1)
        d.bd.db.transaction {
            repeat(10_000) { i ->
                val m = Movimiento(
                    tipo = TipoMovimiento.GASTO,
                    fecha = hoy.minus(azar.nextInt(1_825), DateTimeUnit.DAY),
                    montoCentavos = azar.nextLong(1, 20_000),
                    cuentaId = d.banco,
                    hora = LocalTime(azar.nextInt(24), azar.nextInt(60)),
                    categoriaId = if (i % 3 == 0) d.cafe else d.comida,
                    nota = "Compra número $i",
                    etiqueta = "etiqueta ${i % 20}",
                )
                d.bd.db.insertarFila(
                    when (i % 10) {
                        0 -> m.copy(tipo = TipoMovimiento.INGRESO, categoriaId = d.sueldo)
                        1 -> m.copy(tipo = TipoMovimiento.TRANSFERENCIA, categoriaId = null, cuentaDestinoId = d.efectivo)
                        else -> m
                    },
                    i + 1L,
                )
            }
        }
        val mes = Periodo.mesDe(hoy)
        fun medir(nombre: String, limiteMs: Long, bloque: () -> Any) {
            bloque() // La primera vez incluye la preparación de la consulta.
            val (_, tiempo) = measureTimedValue(bloque)
            println("RENDIMIENTO $nombre: ${tiempo.inWholeMicroseconds / 1000.0} ms")
            assertTrue(tiempo.inWholeMilliseconds < limiteMs, "$nombre tardó $tiempo")
        }
        medir("cambio de mes", 200) {
            listOf(
                d.bd.movimientos.listarEntre(mes), d.bd.resumen.totales(mes, "USD"), d.bd.resumen.porDia(mes, "USD"),
                d.bd.resumen.porCategoria(mes, TipoCategoria.GASTO, "USD"),
            )
        }
        medir("saldos de cuentas", 200) { d.bd.saldos.saldos(hoy) }
        medir("etiquetas", 200) { d.bd.movimientos.etiquetas() }
        medir("búsqueda de texto en todo", 1_000) { d.bd.buscador.buscar(FiltroMovimientos("numero 99")) }
        lateinit var json: String
        medir("exportar respaldo", 3_000) { d.bd.respaldo.exportarJson().also { json = it } }
        medir("restaurar respaldo", 5_000) { d.bd.respaldo.restaurar(d.bd.respaldo.leer(json)) }
        println("RENDIMIENTO tamaño del respaldo: ${json.length / 1024} KB")
    }
}
